package com.zheng.recipe.admin.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zheng.recipe.admin.config.AdminProperties;
import com.zheng.recipe.admin.dto.AdminDashboardVO;
import com.zheng.recipe.admin.dto.AdminImageVO;
import com.zheng.recipe.admin.dto.AdminMealVO;
import com.zheng.recipe.admin.dto.AdminRecipeVO;
import com.zheng.recipe.admin.dto.AdminReportVO;
import com.zheng.recipe.admin.dto.AdminStatsVO;
import com.zheng.recipe.admin.dto.AdminUserVO;
import com.zheng.recipe.admin.dto.PageVO;
import com.zheng.recipe.common.BizException;
import com.zheng.recipe.common.UploadFiles;
import com.zheng.recipe.entity.ImageCheck;
import com.zheng.recipe.entity.Meal;
import com.zheng.recipe.entity.MealMember;
import com.zheng.recipe.entity.MealOrderItem;
import com.zheng.recipe.entity.Recipe;
import com.zheng.recipe.entity.Report;
import com.zheng.recipe.entity.User;
import com.zheng.recipe.mapper.ImageCheckMapper;
import com.zheng.recipe.mapper.MealMapper;
import com.zheng.recipe.mapper.MealMemberMapper;
import com.zheng.recipe.mapper.MealOrderItemMapper;
import com.zheng.recipe.mapper.RecipeMapper;
import com.zheng.recipe.mapper.ReportMapper;
import com.zheng.recipe.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.zheng.recipe.common.BizConstants.AUDIT_NORMAL;
import static com.zheng.recipe.common.BizConstants.AUDIT_PENDING;
import static com.zheng.recipe.common.BizConstants.AUDIT_TAKEN_DOWN;
import static com.zheng.recipe.common.BizConstants.IMAGE_DELETED;
import static com.zheng.recipe.common.BizConstants.IMAGE_PASS;
import static com.zheng.recipe.common.BizConstants.IMAGE_REVIEW;
import static com.zheng.recipe.common.BizConstants.PUBLIC_YES;
import static com.zheng.recipe.common.BizConstants.REPORT_HANDLED;
import static com.zheng.recipe.common.BizConstants.REPORT_PENDING;
import static com.zheng.recipe.common.BizConstants.USER_BANNED;
import static com.zheng.recipe.common.BizConstants.USER_NORMAL;

/**
 * @className ContentAdminService
 * @description 内容治理：仪表盘、巡查公开菜谱、处理举报、复核图片、查看饭局、限制小程序用户
 * @author zhengchaoqun
 * @date 2026/11/27 16:17
 */
@Service
@RequiredArgsConstructor
public class ContentAdminService {

    private static final int PAGE_SIZE = 20;
    private static final int TREND_DAYS = 7;
    private static final String BAN_REMARK = "账号已被限制公开菜谱";

    private final RecipeMapper recipeMapper;

    private final ReportMapper reportMapper;

    private final UserMapper userMapper;

    private final ImageCheckMapper imageCheckMapper;

    private final MealMapper mealMapper;

    private final MealMemberMapper mealMemberMapper;

    private final MealOrderItemMapper mealOrderItemMapper;

    private final AdminProperties adminProperties;

    private final AdminLogService adminLogService;

    // ---------------------------------------------------------------- 仪表盘

    public AdminDashboardVO dashboard() {
        // 1. 待办和总量
        AdminStatsVO stats = new AdminStatsVO();
        stats.setPendingReports(reportMapper.selectCount(Wrappers.<Report>lambdaQuery().eq(Report::getStatus, REPORT_PENDING)));
        stats.setPendingRecipes(recipeMapper.selectCount(Wrappers.<Recipe>lambdaQuery()
                .eq(Recipe::getPublicFlag, PUBLIC_YES).eq(Recipe::getAuditStatus, AUDIT_PENDING)));
        stats.setReviewImages(imageCheckMapper.selectCount(Wrappers.<ImageCheck>lambdaQuery().eq(ImageCheck::getStatus, IMAGE_REVIEW)));
        stats.setPublicRecipes(recipeMapper.selectCount(Wrappers.<Recipe>lambdaQuery()
                .eq(Recipe::getPublicFlag, PUBLIC_YES).eq(Recipe::getAuditStatus, AUDIT_NORMAL)));
        stats.setUsers(userMapper.selectCount(null));
        stats.setMeals(mealMapper.selectCount(null));

        // 2. 最近 7 天每天的新增用户和新增菜谱。按天分别计数，写法在 H2 和 MySQL 上都通用
        List<AdminDashboardVO.DayCount> trend = new ArrayList<>();
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("MM-dd");
        LocalDate today = LocalDate.now();
        for (int i = TREND_DAYS - 1; i >= 0; i--) {
            LocalDate day = today.minusDays(i);
            LocalDateTime start = day.atStartOfDay();
            LocalDateTime end = day.plusDays(1).atStartOfDay();
            AdminDashboardVO.DayCount count = new AdminDashboardVO.DayCount();
            count.setDate(day.format(formatter));
            count.setUsers(userMapper.selectCount(Wrappers.<User>lambdaQuery()
                    .ge(User::getCreateTime, start).lt(User::getCreateTime, end)));
            count.setRecipes(recipeMapper.selectCount(Wrappers.<Recipe>lambdaQuery()
                    .ge(Recipe::getCreateTime, start).lt(Recipe::getCreateTime, end)));
            trend.add(count);
        }

        AdminDashboardVO vo = new AdminDashboardVO();
        vo.setStats(stats);
        vo.setTrend(trend);
        return vo;
    }

    // ---------------------------------------------------------------- 菜谱

    public PageVO<AdminRecipeVO> listRecipes(Integer auditStatus, String keyword, Integer page) {
        // 1. 只看作者选择了公开的菜谱（未公开的属于用户私人内容，后台不展示），可按审核状态和菜名筛选
        LambdaQueryWrapper<Recipe> query = Wrappers.<Recipe>lambdaQuery()
                .eq(Recipe::getPublicFlag, PUBLIC_YES)
                .eq(auditStatus != null, Recipe::getAuditStatus, auditStatus)
                .like(StringUtils.hasText(keyword), Recipe::getName, keyword);
        long total = recipeMapper.selectCount(query);
        List<Recipe> recipes = recipeMapper.selectList(query.orderByDesc(Recipe::getUpdateTime).last(limit(page)));
        if (recipes.isEmpty()) {
            return new PageVO<>(total, Collections.<AdminRecipeVO>emptyList());
        }

        // 2. 批量查作者和各菜谱的待处理举报数
        Map<Long, User> authorMap = userMap(recipes.stream().map(Recipe::getUserId).collect(Collectors.toSet()));
        Map<Long, Long> reportCountMap = reportMapper.selectList(Wrappers.<Report>lambdaQuery()
                        .in(Report::getRecipeId, recipes.stream().map(Recipe::getId).collect(Collectors.toList()))
                        .eq(Report::getStatus, REPORT_PENDING))
                .stream().collect(Collectors.groupingBy(Report::getRecipeId, Collectors.counting()));

        // 3. 组装
        List<AdminRecipeVO> list = new ArrayList<>();
        for (Recipe recipe : recipes) {
            User author = authorMap.get(recipe.getUserId());
            AdminRecipeVO vo = new AdminRecipeVO();
            vo.setId(recipe.getId());
            vo.setName(recipe.getName());
            vo.setCoverUrl(recipe.getCoverUrl());
            vo.setCategory(recipe.getCategory());
            vo.setIngredients(recipe.getIngredients());
            vo.setSteps(recipe.getSteps());
            vo.setImages(recipe.getImages());
            vo.setMealTypes(recipe.getMealTypes());
            vo.setSourceAuthor(recipe.getSourceAuthor());
            vo.setFavoriteCount(recipe.getFavoriteCount());
            vo.setCreateTime(recipe.getCreateTime());
            vo.setRemark(recipe.getRemark());
            vo.setAuthorId(recipe.getUserId());
            vo.setAuthorName(author == null ? "" : author.getNickname());
            vo.setAuditStatus(recipe.getAuditStatus());
            vo.setAuditRemark(recipe.getAuditRemark());
            vo.setForkCount(recipe.getForkCount());
            vo.setPendingReports(reportCountMap.getOrDefault(recipe.getId(), 0L));
            vo.setUpdateTime(recipe.getUpdateTime());
            list.add(vo);
        }
        return new PageVO<>(total, list);
    }

    @Transactional(rollbackFor = Exception.class)
    public void takedownRecipe(Long id, String reason) {
        // 1. 下架：从广场消失，作者自己仍能看到并得知原因；已被别人复制走的副本不受影响
        Recipe recipe = updateAudit(id, AUDIT_TAKEN_DOWN, reason.trim());
        // 2. 这道菜的举报视为已处理
        closeReports(id);
        adminLogService.record("下架菜谱", recipe.getName() + "（ID " + id + "）：" + reason.trim());
    }

    @Transactional(rollbackFor = Exception.class)
    public void approveRecipe(Long id) {
        // 1. 通过审核或恢复上架
        Recipe recipe = updateAudit(id, AUDIT_NORMAL, null);
        // 2. 管理员确认内容没问题，针对它的举报一并关闭
        closeReports(id);
        adminLogService.record("通过菜谱", recipe.getName() + "（ID " + id + "）");
    }

    // ---------------------------------------------------------------- 举报

    public PageVO<AdminReportVO> listReports(Integer status, Integer page) {
        // 1. 查举报，最新的在前
        LambdaQueryWrapper<Report> query = Wrappers.<Report>lambdaQuery().eq(status != null, Report::getStatus, status);
        long total = reportMapper.selectCount(query);
        List<Report> reports = reportMapper.selectList(query.orderByDesc(Report::getId).last(limit(page)));
        if (reports.isEmpty()) {
            return new PageVO<>(total, Collections.<AdminReportVO>emptyList());
        }

        // 2. 批量查被举报的菜谱和举报人。作者已删除的菜谱查不到，列表里显示为"已删除"
        Map<Long, Recipe> recipeMap = recipeMapper.selectBatchIds(
                        reports.stream().map(Report::getRecipeId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Recipe::getId, Function.identity()));
        Map<Long, User> reporterMap = userMap(reports.stream().map(Report::getReporterId).collect(Collectors.toSet()));

        // 3. 组装
        List<AdminReportVO> list = new ArrayList<>();
        for (Report report : reports) {
            Recipe recipe = recipeMap.get(report.getRecipeId());
            User reporter = reporterMap.get(report.getReporterId());
            AdminReportVO vo = new AdminReportVO();
            vo.setId(report.getId());
            vo.setRecipeId(report.getRecipeId());
            vo.setRecipeName(recipe == null ? null : recipe.getName());
            vo.setRecipeAuditStatus(recipe == null ? null : recipe.getAuditStatus());
            vo.setReporterName(reporter == null ? "" : reporter.getNickname());
            vo.setReason(report.getReason());
            vo.setStatus(report.getStatus());
            vo.setCreateTime(report.getCreateTime());
            list.add(vo);
        }
        return new PageVO<>(total, list);
    }

    /**
     * 忽略举报：内容没有问题，只把这一条举报标为已处理
     */
    public void dismissReport(Long id) {
        reportMapper.update(null, Wrappers.<Report>lambdaUpdate()
                .eq(Report::getId, id)
                .set(Report::getStatus, REPORT_HANDLED)
                .set(Report::getHandleTime, LocalDateTime.now()));
        adminLogService.record("忽略举报", "举报 ID " + id);
    }

    // ---------------------------------------------------------------- 图片

    public PageVO<AdminImageVO> listImages(String status, Integer page) {
        // 1. 查图片检测记录
        LambdaQueryWrapper<ImageCheck> query = Wrappers.<ImageCheck>lambdaQuery()
                .eq(StringUtils.hasText(status), ImageCheck::getStatus, status);
        long total = imageCheckMapper.selectCount(query);
        List<ImageCheck> checks = imageCheckMapper.selectList(query.orderByDesc(ImageCheck::getId).last(limit(page)));
        if (checks.isEmpty()) {
            return new PageVO<>(total, Collections.<AdminImageVO>emptyList());
        }

        // 2. 带上上传人
        Map<Long, User> uploaderMap = userMap(checks.stream().map(ImageCheck::getUserId).collect(Collectors.toSet()));
        List<AdminImageVO> list = new ArrayList<>();
        for (ImageCheck check : checks) {
            User uploader = uploaderMap.get(check.getUserId());
            AdminImageVO vo = new AdminImageVO();
            vo.setId(check.getId());
            vo.setUrl(check.getUrl());
            vo.setUserId(check.getUserId());
            vo.setUserName(uploader == null ? "" : uploader.getNickname());
            vo.setStatus(check.getStatus());
            vo.setLabel(check.getLabel());
            vo.setCreateTime(check.getCreateTime());
            list.add(vo);
        }
        return new PageVO<>(total, list);
    }

    public void passImage(Long id) {
        ImageCheck check = requireImage(id);
        check.setStatus(IMAGE_PASS);
        check.setUpdateTime(LocalDateTime.now());
        imageCheckMapper.updateById(check);
        adminLogService.record("通过图片", check.getUrl());
    }

    public void deleteImage(Long id) {
        // 删除文件本身：所有引用这张图的菜谱、头像都会变成占位图
        ImageCheck check = requireImage(id);
        UploadFiles.delete(adminProperties.getUpload().getDir(), check.getRelativePath());
        check.setStatus(IMAGE_DELETED);
        check.setUpdateTime(LocalDateTime.now());
        imageCheckMapper.updateById(check);
        adminLogService.record("删除图片", check.getUrl());
    }

    // ---------------------------------------------------------------- 饭局

    public PageVO<AdminMealVO> listMeals(String status, String keyword, Integer page) {
        // 1. 查饭局：点菜中、已结束、已解散的都能看到，可按状态筛选、按名称搜索，按创建时间从新到旧排
        LambdaQueryWrapper<Meal> query = Wrappers.<Meal>lambdaQuery()
                .eq(StringUtils.hasText(status), Meal::getStatus, status)
                .like(StringUtils.hasText(keyword), Meal::getTitle, keyword);
        long total = mealMapper.selectCount(query);
        List<Meal> meals = mealMapper.selectList(query.orderByDesc(Meal::getCreateTime).orderByDesc(Meal::getId).last(limit(page)));
        if (meals.isEmpty()) {
            return new PageVO<>(total, Collections.<AdminMealVO>emptyList());
        }

        // 2. 批量查发起人、参与人数、已点份数
        List<Long> mealIds = meals.stream().map(Meal::getId).collect(Collectors.toList());
        Map<Long, User> ownerMap = userMap(meals.stream().map(Meal::getOwnerId).collect(Collectors.toSet()));
        Map<Long, Long> memberCountMap = mealMemberMapper.selectList(
                        Wrappers.<MealMember>lambdaQuery().in(MealMember::getMealId, mealIds))
                .stream().collect(Collectors.groupingBy(MealMember::getMealId, Collectors.counting()));
        Map<Long, Long> totalCountMap = mealOrderItemMapper.selectList(
                        Wrappers.<MealOrderItem>lambdaQuery().in(MealOrderItem::getMealId, mealIds))
                .stream().collect(Collectors.groupingBy(MealOrderItem::getMealId,
                        Collectors.summingLong(MealOrderItem::getQuantity)));

        // 3. 组装
        List<AdminMealVO> list = new ArrayList<>();
        for (Meal meal : meals) {
            User owner = ownerMap.get(meal.getOwnerId());
            AdminMealVO vo = new AdminMealVO();
            vo.setId(meal.getId());
            vo.setTitle(meal.getTitle());
            vo.setMealTime(meal.getMealTime());
            vo.setRemark(meal.getRemark());
            vo.setStatus(meal.getStatus());
            vo.setOwnerId(meal.getOwnerId());
            vo.setOwnerName(owner == null ? "" : owner.getNickname());
            vo.setMemberCount(memberCountMap.getOrDefault(meal.getId(), 0L));
            vo.setTotalCount(totalCountMap.getOrDefault(meal.getId(), 0L));
            vo.setCreateTime(meal.getCreateTime());
            list.add(vo);
        }
        return new PageVO<>(total, list);
    }

    // ---------------------------------------------------------------- 小程序用户

    public PageVO<AdminUserVO> listUsers(String keyword, Integer page) {
        // 1. 查用户，可按昵称搜索
        LambdaQueryWrapper<User> query = Wrappers.<User>lambdaQuery()
                .like(StringUtils.hasText(keyword), User::getNickname, keyword);
        long total = userMapper.selectCount(query);
        List<User> users = userMapper.selectList(query.orderByDesc(User::getId).last(limit(page)));
        if (users.isEmpty()) {
            return new PageVO<>(total, Collections.<AdminUserVO>emptyList());
        }

        // 2. 批量统计每人公开的菜谱数
        Map<Long, Long> publicCountMap = recipeMapper.selectList(Wrappers.<Recipe>lambdaQuery()
                        .select(Recipe::getUserId)
                        .in(Recipe::getUserId, users.stream().map(User::getId).collect(Collectors.toList()))
                        .eq(Recipe::getPublicFlag, PUBLIC_YES))
                .stream().collect(Collectors.groupingBy(Recipe::getUserId, Collectors.counting()));

        // 3. 组装。openid、token 属于敏感信息，不返回给后台页面
        List<AdminUserVO> list = new ArrayList<>();
        for (User user : users) {
            AdminUserVO vo = new AdminUserVO();
            vo.setId(user.getId());
            vo.setNickname(user.getNickname());
            vo.setAvatarUrl(user.getAvatarUrl());
            vo.setStatus(user.getStatus());
            vo.setPublicRecipes(publicCountMap.getOrDefault(user.getId(), 0L));
            vo.setCreateTime(user.getCreateTime());
            list.add(vo);
        }
        return new PageVO<>(total, list);
    }

    @Transactional(rollbackFor = Exception.class)
    public void banUser(Long id) {
        // 1. 限制该用户今后公开菜谱（仍可正常使用自己的菜谱和饭局）
        User user = requireUser(id);
        userMapper.update(null, Wrappers.<User>lambdaUpdate().eq(User::getId, id).set(User::getStatus, USER_BANNED));
        // 2. 把他已经公开、还没被下架的菜谱全部下架
        recipeMapper.update(null, Wrappers.<Recipe>lambdaUpdate()
                .eq(Recipe::getUserId, id)
                .eq(Recipe::getPublicFlag, PUBLIC_YES)
                .ne(Recipe::getAuditStatus, AUDIT_TAKEN_DOWN)
                .set(Recipe::getAuditStatus, AUDIT_TAKEN_DOWN)
                .set(Recipe::getAuditRemark, BAN_REMARK));
        adminLogService.record("限制用户公开", user.getNickname() + "（ID " + id + "）");
    }

    public void unbanUser(Long id) {
        // 只解除限制；之前被下架的菜谱不会自动恢复，需要在菜谱列表里逐个通过
        User user = requireUser(id);
        userMapper.update(null, Wrappers.<User>lambdaUpdate().eq(User::getId, id).set(User::getStatus, USER_NORMAL));
        adminLogService.record("解除用户限制", user.getNickname() + "（ID " + id + "）");
    }

    // ---------------------------------------------------------------- 内部方法

    private Recipe updateAudit(Long recipeId, int auditStatus, String remark) {
        Recipe recipe = recipeMapper.selectById(recipeId);
        if (recipe == null) {
            throw new BizException("菜谱不存在，可能已被作者删除");
        }
        // 用 set 明确写入，备注为 null 时也要把旧的下架原因清掉
        recipeMapper.update(null, Wrappers.<Recipe>lambdaUpdate()
                .eq(Recipe::getId, recipeId)
                .set(Recipe::getAuditStatus, auditStatus)
                .set(Recipe::getAuditRemark, remark));
        return recipe;
    }

    private void closeReports(Long recipeId) {
        reportMapper.update(null, Wrappers.<Report>lambdaUpdate()
                .eq(Report::getRecipeId, recipeId)
                .eq(Report::getStatus, REPORT_PENDING)
                .set(Report::getStatus, REPORT_HANDLED)
                .set(Report::getHandleTime, LocalDateTime.now()));
    }

    private User requireUser(Long id) {
        User user = userMapper.selectById(id);
        if (user == null) {
            throw new BizException("用户不存在");
        }
        return user;
    }

    private ImageCheck requireImage(Long id) {
        ImageCheck check = imageCheckMapper.selectById(id);
        if (check == null) {
            throw new BizException("图片记录不存在");
        }
        return check;
    }

    private Map<Long, User> userMap(Collection<Long> userIds) {
        return userMapper.selectBatchIds(userIds).stream().collect(Collectors.toMap(User::getId, Function.identity()));
    }

    /** 页码和条数都是服务端算出的整数，拼进 SQL 没有注入风险 */
    private String limit(Integer page) {
        int offset = (Math.max(page == null ? 1 : page, 1) - 1) * PAGE_SIZE;
        return "limit " + PAGE_SIZE + " offset " + offset;
    }
}
