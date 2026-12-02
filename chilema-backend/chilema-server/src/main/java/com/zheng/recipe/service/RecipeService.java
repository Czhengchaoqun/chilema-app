package com.zheng.recipe.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zheng.recipe.common.BizException;
import com.zheng.recipe.common.UserContext;
import com.zheng.recipe.dto.IngredientDTO;
import com.zheng.recipe.dto.RecipeBatchRequest;
import com.zheng.recipe.dto.RecipeBatchResultVO;
import com.zheng.recipe.dto.RecipeForkAllVO;
import com.zheng.recipe.dto.RecipeSaveRequest;
import com.zheng.recipe.dto.RecipeVO;
import com.zheng.recipe.entity.Report;
import com.zheng.recipe.dto.StepDTO;
import com.zheng.recipe.entity.Favorite;
import com.zheng.recipe.entity.Meal;
import com.zheng.recipe.entity.MealMember;
import com.zheng.recipe.entity.MealRecipe;
import com.zheng.recipe.entity.Recipe;
import com.zheng.recipe.entity.User;
import com.zheng.recipe.mapper.FavoriteMapper;
import com.zheng.recipe.mapper.MealMapper;
import com.zheng.recipe.mapper.MealMemberMapper;
import com.zheng.recipe.mapper.MealRecipeMapper;
import com.zheng.recipe.mapper.RecipeMapper;
import com.zheng.recipe.mapper.ReportMapper;
import com.zheng.recipe.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.zheng.recipe.common.BizConstants.AUDIT_NORMAL;
import static com.zheng.recipe.common.BizConstants.AUDIT_PENDING;
import static com.zheng.recipe.common.BizConstants.MEAL_STANDING;
import static com.zheng.recipe.common.BizConstants.PUBLIC_NO;
import static com.zheng.recipe.common.BizConstants.PUBLIC_YES;
import static com.zheng.recipe.common.BizConstants.REPORT_PENDING;
import static com.zheng.recipe.common.BizConstants.USER_BANNED;

/**
 * @className RecipeService
 * @description 菜谱的录入、修改、删除与查询
 * @author zhengchaoqun
 * @date 2026/11/27 14:11
 */
@Service
@RequiredArgsConstructor
public class RecipeService {

    private static final String DEFAULT_CATEGORY = "其他";

    /** 一步最多配几张图 */
    private static final int MAX_STEP_IMAGES = 6;

    /** 可选的用餐时段，保存时按这个顺序存 */
    private static final List<String> MEAL_TYPES = Arrays.asList("早餐", "午餐", "晚餐");

    /** 一键收录作者全部菜谱时，单次最多收录多少道，避免一次请求写入太多 */
    private static final int FORK_ALL_LIMIT = 100;

    /** 广场每页条数 */
    private static final int PUBLIC_PAGE_SIZE = 20;

    /** 广场排序方式：最多人收录。其余取值一律按最新排序 */
    private static final String SORT_HOT = "hot";

    private static final String IMPORTED_IMAGE_TIP = "成品图或步骤图里有从其他平台导入的图片，换成自己拍的照片后才能公开";

    private static final String BATCH_PUBLISH = "publish";
    private static final String BATCH_UNPUBLISH = "unpublish";
    private static final String BATCH_DELETE = "delete";

    private final RecipeMapper recipeMapper;

    private final MealRecipeMapper mealRecipeMapper;

    private final MealMemberMapper mealMemberMapper;

    private final MealMapper mealMapper;

    private final UserMapper userMapper;

    private final ReportMapper reportMapper;

    private final FavoriteMapper favoriteMapper;

    private final ContentSecurityService contentSecurityService;

    private final ObjectMapper objectMapper;

    public RecipeVO save(RecipeSaveRequest request) {
        Long userId = UserContext.currentUserId();
        LocalDateTime now = LocalDateTime.now();

        // 1. 新增时新建对象；修改时取出本人的菜谱（不是本人的会抛错）
        Recipe recipe;
        if (request.getId() == null) {
            recipe = new Recipe();
            recipe.setUserId(userId);
            recipe.setCreateTime(now);
        } else {
            recipe = getOwnedRecipe(request.getId(), userId);
        }
        // 记下保存前是否公开、原来的视频是哪个，第 4 步判断视频要不要重新审核时用
        boolean wasPublic = recipe.getPublicFlag() != null && recipe.getPublicFlag() == PUBLIC_YES;
        String oldVideoUrl = recipe.getVideoUrl() == null ? "" : recipe.getVideoUrl();

        // 2. 整理内容：快速录入只有菜名，分类缺省归到"其他"
        recipe.setName(request.getName().trim());
        recipe.setCategory(StringUtils.hasText(request.getCategory()) ? request.getCategory().trim() : DEFAULT_CATEGORY);
        recipe.setRemark(request.getRemark());
        // 2.1 成品图：第一张同时作为封面，列表和分享卡片都用它。没传图片列表时沿用单张封面
        List<String> images = new ArrayList<>();
        if (request.getImages() != null) {
            request.getImages().stream().filter(StringUtils::hasText).forEach(images::add);
        } else if (StringUtils.hasText(request.getCoverUrl())) {
            images.add(request.getCoverUrl());
        }
        // 图片被删光时封面写空串而不是 null：按主键更新会跳过值为 null 的字段，写 null 的话旧封面去不掉
        recipe.setCoverUrl(images.isEmpty() ? "" : images.get(0));
        // 2.2 适合哪一餐：只认早餐、午餐、晚餐，其余忽略；首尾各带一个逗号，方便按单个时段筛选
        if (request.getMealTypes() != null) {
            String mealTypes = MEAL_TYPES.stream().filter(request.getMealTypes()::contains).collect(Collectors.joining(","));
            recipe.setMealTypes(mealTypes.isEmpty() ? "" : "," + mealTypes + ",");
        }
        // 2.4 导入来源和原文：不传表示不修改。表情符号是 4 字节字符，有的库表存不了，统一去掉
        if (request.getImportSource() != null) {
            recipe.setImportSource(request.getImportSource().trim());
        }
        if (request.getSourceText() != null) {
            recipe.setSourceText(request.getSourceText().replaceAll("[\\x{10000}-\\x{10FFFF}]", "").trim());
        }
        // 2.5 视频：不传表示不修改，传空串表示去掉。只接受通过视频上传接口传到本服务的视频，不能填别处的地址
        if (request.getVideoUrl() != null) {
            String videoUrl = request.getVideoUrl().trim();
            if (!videoUrl.isEmpty() && !FileService.isUploadedVideo(videoUrl)) {
                throw new BizException("视频地址不正确，请重新上传视频");
            }
            recipe.setVideoUrl(videoUrl);
        }
        // 2.3 食材和步骤：丢弃空行
        List<IngredientDTO> ingredients = request.getIngredients() == null ? new ArrayList<>()
                : request.getIngredients().stream()
                .filter(i -> i != null && StringUtils.hasText(i.getName()))
                .collect(Collectors.toList());
        List<StepDTO> steps = new ArrayList<>();
        if (request.getSteps() != null) {
            for (StepDTO step : request.getSteps()) {
                if (step == null) {
                    continue;
                }
                // 步骤图：新版小程序传 images（可以多张），旧版只传 imageUrl（一张）。统一存成 images，imageUrl 保持为第一张
                List<String> stepImages = new ArrayList<>();
                if (step.getImages() != null) {
                    step.getImages().stream().filter(StringUtils::hasText).limit(MAX_STEP_IMAGES).forEach(stepImages::add);
                } else if (StringUtils.hasText(step.getImageUrl())) {
                    stepImages.add(step.getImageUrl());
                }
                step.setImages(stepImages);
                step.setImageUrl(stepImages.isEmpty() ? "" : stepImages.get(0));
                if (StringUtils.hasText(step.getText()) || !stepImages.isEmpty()) {
                    steps.add(step);
                }
            }
        }
        try {
            recipe.setIngredients(objectMapper.writeValueAsString(ingredients));
            recipe.setSteps(objectMapper.writeValueAsString(steps));
            recipe.setImages(objectMapper.writeValueAsString(images));
        } catch (JsonProcessingException e) {
            throw new BizException("菜谱内容格式不正确");
        }
        recipe.setUpdateTime(now);

        // 3. 内容安全检测：把菜名、食材、步骤、备注拼在一起送检，明确违规的不允许保存（不公开的菜谱也会在饭局里被好友看到）
        StringBuilder text = new StringBuilder(recipe.getName());
        ingredients.forEach(i -> text.append('\n').append(i.getName()).append(' ').append(i.getAmount() == null ? "" : i.getAmount()));
        steps.forEach(s -> text.append('\n').append(s.getText() == null ? "" : s.getText()));
        text.append('\n').append(recipe.getRemark() == null ? "" : recipe.getRemark());
        ContentSecurityService.TextResult checkResult = contentSecurityService.checkText(userId, text.toString());
        if (checkResult == ContentSecurityService.TextResult.RISKY) {
            throw new BizException("内容含有不适合发布的信息，请修改后再保存");
        }

        // 4. 处理公开状态
        boolean wantPublic = Boolean.TRUE.equals(request.getPublicFlag());
        int auditStatus = recipe.getAuditStatus() == null ? AUDIT_NORMAL : recipe.getAuditStatus();
        if (wantPublic) {
            // 4.1 被限制的用户不能公开
            assertCanPublish(userId);
            // 4.2 成品图、步骤图里还有从其他平台导入的图片时不能公开：那是别人的图，自己留着看可以，不能再往外传播
            if (FileService.hasImported(recipe.getImages()) || FileService.hasImported(recipe.getSteps())) {
                throw new BizException(IMPORTED_IMAGE_TIP);
            }
            // 4.3 需要人工审核的进入待审核状态
            auditStatus = auditStatusWhenPublish(auditStatus, checkResult);
            // 4.4 视频没有机器审核，只能人工看：带视频的菜谱刚公开、或公开着的时候换了视频，都要管理员通过后才进广场。
            //     已经公开且视频没换的不用重新审核，否则作者每改一个字都要等一次
            String videoUrl = recipe.getVideoUrl() == null ? "" : recipe.getVideoUrl();
            if (!videoUrl.isEmpty() && (!wasPublic || !videoUrl.equals(oldVideoUrl))) {
                auditStatus = AUDIT_PENDING;
            }
        }
        // 4.5 取消公开时保留原审核状态，这样被下架过的菜谱再次公开时仍需审核
        recipe.setPublicFlag(wantPublic ? PUBLIC_YES : PUBLIC_NO);
        recipe.setAuditStatus(auditStatus);

        // 5. 落库
        if (recipe.getId() == null) {
            recipeMapper.insert(recipe);
        } else {
            recipeMapper.updateById(recipe);
        }
        return toVO(recipe, userId, null, true);
    }

    public void delete(Long id) {
        // 逻辑删除：已发起的饭局里这道菜会从菜单中消失，但不影响饭局本身
        Recipe recipe = getOwnedRecipe(id, UserContext.currentUserId());
        recipeMapper.deleteById(recipe.getId());
    }

    /**
     * 批量公开、取消公开或删除自己的菜谱。只处理属于当前用户的菜谱，传入别人的 ID 会被忽略
     */
    public RecipeBatchResultVO batch(RecipeBatchRequest request) {
        Long userId = UserContext.currentUserId();
        RecipeBatchResultVO result = new RecipeBatchResultVO();

        // 1. 取出本人的菜谱
        List<Recipe> recipes = recipeMapper.selectList(Wrappers.<Recipe>lambdaQuery()
                .eq(Recipe::getUserId, userId)
                .in(Recipe::getId, request.getIds()));
        if (recipes.isEmpty()) {
            throw new BizException("所选菜谱不存在或已删除，请刷新后重试");
        }
        List<Long> ownedIds = recipes.stream().map(Recipe::getId).collect(Collectors.toList());

        if (BATCH_DELETE.equals(request.getAction())) {
            // 2. 删除：逻辑删除，已发起的饭局菜单里这些菜会消失
            recipeMapper.delete(Wrappers.<Recipe>lambdaQuery().in(Recipe::getId, ownedIds));
            result.setSuccessCount(recipes.size());
        } else if (BATCH_UNPUBLISH.equals(request.getAction())) {
            // 3. 取消公开：只改公开标记，保留审核状态（被下架过的再次公开时仍需审核）
            recipeMapper.update(null, Wrappers.<Recipe>lambdaUpdate()
                    .in(Recipe::getId, ownedIds)
                    .set(Recipe::getPublicFlag, PUBLIC_NO));
            result.setSuccessCount(recipes.size());
        } else if (BATCH_PUBLISH.equals(request.getAction())) {
            // 4. 公开：和单个保存走同样的规则，逐个做内容检测
            assertCanPublish(userId);
            for (Recipe recipe : recipes) {
                int auditStatus = recipe.getAuditStatus() == null ? AUDIT_NORMAL : recipe.getAuditStatus();
                // 4.1 已经公开的不重复检测，按当前状态计数
                if (recipe.getPublicFlag() != null && recipe.getPublicFlag() == PUBLIC_YES) {
                    countPublished(result, auditStatus);
                    continue;
                }
                // 4.2 成品图、步骤图里还有从其他平台导入的图片的不公开，单独告诉用户
                if (FileService.hasImported(recipe.getImages()) || FileService.hasImported(recipe.getSteps())) {
                    result.getImportedNames().add(recipe.getName());
                    continue;
                }
                // 4.3 食材和步骤存的是 JSON，里面就是用户写的文字，直接整段送检
                String text = recipe.getName() + "\n" + recipe.getIngredients() + "\n" + recipe.getSteps()
                        + "\n" + (recipe.getRemark() == null ? "" : recipe.getRemark());
                ContentSecurityService.TextResult checkResult = contentSecurityService.checkText(userId, text);
                if (checkResult == ContentSecurityService.TextResult.RISKY) {
                    // 4.4 违规的这一道不公开，其余继续处理，最后一起告诉用户
                    result.getFailedNames().add(recipe.getName());
                    continue;
                }
                auditStatus = auditStatusWhenPublish(auditStatus, checkResult);
                // 4.5 带视频的要管理员看过视频才进广场
                if (StringUtils.hasText(recipe.getVideoUrl())) {
                    auditStatus = AUDIT_PENDING;
                }
                recipeMapper.update(null, Wrappers.<Recipe>lambdaUpdate()
                        .eq(Recipe::getId, recipe.getId())
                        .set(Recipe::getPublicFlag, PUBLIC_YES)
                        .set(Recipe::getAuditStatus, auditStatus));
                countPublished(result, auditStatus);
            }
        } else {
            throw new BizException("不支持的操作");
        }
        return result;
    }

    private void countPublished(RecipeBatchResultVO result, int auditStatus) {
        if (auditStatus == AUDIT_NORMAL) {
            result.setSuccessCount(result.getSuccessCount() + 1);
        } else {
            result.setPendingCount(result.getPendingCount() + 1);
        }
    }

    /**
     * 被限制的用户不能公开菜谱
     */
    private void assertCanPublish(Long userId) {
        User user = userMapper.selectById(userId);
        if (user != null && user.getStatus() != null && user.getStatus() == USER_BANNED) {
            throw new BizException("你的账号已被限制公开菜谱");
        }
    }

    /**
     * 公开一道菜谱时它应处的审核状态：机器拿不准的内容、以及曾被下架或还在审核中的菜谱，
     * 都要管理员通过后才进广场。审核状态只能由管理员改回正常，作者反复保存或批量公开都不能绕过审核
     */
    private int auditStatusWhenPublish(int currentAuditStatus, ContentSecurityService.TextResult checkResult) {
        if (checkResult == ContentSecurityService.TextResult.REVIEW || currentAuditStatus != AUDIT_NORMAL) {
            return AUDIT_PENDING;
        }
        return AUDIT_NORMAL;
    }

    public RecipeVO get(Long id) {
        Long userId = UserContext.currentUserId();
        // 1. 查菜谱
        Recipe recipe = recipeMapper.selectById(id);
        if (recipe == null) {
            throw new BizException("菜谱不存在或已删除");
        }
        // 2. 权限：本人可看；公开到广场且审核正常的任何人可看；其余只有在"包含这道菜的饭局"或作者的常用菜单里是参与人才可看（好友点菜时查看做法）
        if (!recipe.getUserId().equals(userId) && !isPublic(recipe)) {
            List<Long> mealIds = mealRecipeMapper.selectList(
                            Wrappers.<MealRecipe>lambdaQuery().eq(MealRecipe::getRecipeId, id))
                    .stream().map(MealRecipe::getMealId).collect(Collectors.toList());
            boolean joined = !mealIds.isEmpty() && mealMemberMapper.selectCount(
                    Wrappers.<MealMember>lambdaQuery()
                            .eq(MealMember::getUserId, userId)
                            .in(MealMember::getMealId, mealIds)) > 0;
            // 作者的常用菜单包含他的全部菜谱，参加了常用菜单的人同样可以看
            if (!joined) {
                Meal standing = mealMapper.selectOne(Wrappers.<Meal>lambdaQuery()
                        .eq(Meal::getOwnerId, recipe.getUserId())
                        .eq(Meal::getStanding, MEAL_STANDING)
                        .orderByAsc(Meal::getId)
                        .last("limit 1"));
                joined = standing != null && mealMemberMapper.selectCount(
                        Wrappers.<MealMember>lambdaQuery()
                                .eq(MealMember::getUserId, userId)
                                .eq(MealMember::getMealId, standing.getId())) > 0;
            }
            if (!joined) {
                throw new BizException("无权查看这道菜谱");
            }
        }
        // 3. 带上作者信息和"我是否已收藏"，查看别人的菜谱时展示
        RecipeVO vo = toVO(recipe, userId, userMapper.selectById(recipe.getUserId()), true);
        vo.setFavorited(favoriteMapper.selectCount(Wrappers.<Favorite>lambdaQuery()
                .eq(Favorite::getUserId, userId)
                .eq(Favorite::getRecipeId, id)) > 0);
        return vo;
    }

    public List<RecipeVO> listMine(String category, String keyword) {
        Long userId = UserContext.currentUserId();
        List<Recipe> recipes = recipeMapper.selectList(Wrappers.<Recipe>lambdaQuery()
                .eq(Recipe::getUserId, userId)
                .eq(StringUtils.hasText(category), Recipe::getCategory, category)
                // 关键字匹配菜名或食材
                .and(StringUtils.hasText(keyword), w -> w.like(Recipe::getName, keyword).or().like(Recipe::getIngredients, keyword))
                .orderByDesc(Recipe::getUpdateTime));
        return recipes.stream().map(r -> toVO(r, userId, null, false)).collect(Collectors.toList());
    }

    public List<RecipeVO> listPublic(String category, String keyword, String mealType, String sort, Long authorId, Integer page) {
        Long userId = UserContext.currentUserId();

        // 1. 筛选条件：已公开且审核正常
        LambdaQueryWrapper<Recipe> query = Wrappers.<Recipe>lambdaQuery()
                .eq(Recipe::getPublicFlag, PUBLIC_YES)
                .eq(Recipe::getAuditStatus, AUDIT_NORMAL)
                // 传了作者时只看这个人公开的菜谱，用于"作者的其他菜"
                .eq(authorId != null, Recipe::getUserId, authorId)
                .eq(StringUtils.hasText(category), Recipe::getCategory, category)
                // 用餐时段存成 ",早餐,晚餐," 的形式，带着两边的逗号去匹配才不会误中
                .like(StringUtils.hasText(mealType), Recipe::getMealTypes, "," + mealType + ",")
                // 关键字匹配菜名或食材。食材存的是 JSON 文本，直接在整段文本里找，"鸡蛋"能搜出用到鸡蛋的菜
                .and(StringUtils.hasText(keyword), w -> w.like(Recipe::getName, keyword).or().like(Recipe::getIngredients, keyword));

        // 2. 排序："最多人收录"按被收录次数、再按被收藏次数从高到低；默认按最新。
        //    最后都以 ID 兜底，保证次数相同的菜谱顺序固定，翻页时不会重复或漏掉
        if (SORT_HOT.equals(sort)) {
            query.orderByDesc(Recipe::getForkCount).orderByDesc(Recipe::getFavoriteCount);
        }
        query.orderByDesc(Recipe::getId);

        // 3. 分页查询。页码和条数都是服务端算出的整数，拼进 limit 没有注入风险
        int offset = (Math.max(page == null ? 1 : page, 1) - 1) * PUBLIC_PAGE_SIZE;
        List<Recipe> recipes = recipeMapper.selectList(query.last("limit " + PUBLIC_PAGE_SIZE + " offset " + offset));
        return toPublicVOs(recipes, userId);
    }

    public void favorite(Long id) {
        Long userId = UserContext.currentUserId();

        // 1. 只能收藏广场上别人的菜谱
        Recipe recipe = recipeMapper.selectById(id);
        if (recipe == null || !isPublic(recipe)) {
            throw new BizException("这道菜谱不存在，或作者已取消公开");
        }
        if (recipe.getUserId().equals(userId)) {
            throw new BizException("这是你自己的菜谱，不用收藏");
        }

        // 2. 记录收藏。已经收藏过（包括连点两次同时到达）时由唯一索引拦住，直接当作成功，不重复计数
        Favorite favorite = new Favorite();
        favorite.setUserId(userId);
        favorite.setRecipeId(id);
        favorite.setCreateTime(LocalDateTime.now());
        try {
            favoriteMapper.insert(favorite);
        } catch (DuplicateKeyException e) {
            return;
        }

        // 3. 被收藏次数 +1，在数据库里自增，避免并发时少计
        recipeMapper.update(null, Wrappers.<Recipe>lambdaUpdate()
                .eq(Recipe::getId, id)
                .setSql("favorite_count = favorite_count + 1"));
    }

    public void unfavorite(Long id) {
        Long userId = UserContext.currentUserId();

        // 1. 删除收藏记录。不校验菜谱是否还公开：已经下架或取消公开的菜谱也要能取消收藏
        int deleted = favoriteMapper.delete(Wrappers.<Favorite>lambdaQuery()
                .eq(Favorite::getUserId, userId)
                .eq(Favorite::getRecipeId, id));

        // 2. 确实删掉了才 -1，并且不减到 0 以下
        if (deleted > 0) {
            recipeMapper.update(null, Wrappers.<Recipe>lambdaUpdate()
                    .eq(Recipe::getId, id)
                    .gt(Recipe::getFavoriteCount, 0)
                    .setSql("favorite_count = favorite_count - 1"));
        }
    }

    public List<RecipeVO> listFavorites() {
        Long userId = UserContext.currentUserId();

        // 1. 我收藏的菜谱 ID，最近收藏的在前
        List<Long> recipeIds = favoriteMapper.selectList(Wrappers.<Favorite>lambdaQuery()
                        .eq(Favorite::getUserId, userId)
                        .orderByDesc(Favorite::getId))
                .stream().map(Favorite::getRecipeId).collect(Collectors.toList());
        if (recipeIds.isEmpty()) {
            return Collections.emptyList();
        }

        // 2. 只返回目前仍在广场上的。作者取消公开、删除或被下架的菜谱已经看不了，列表里不展示
        Map<Long, Recipe> recipeMap = recipeMapper.selectBatchIds(recipeIds).stream()
                .filter(this::isPublic)
                .collect(Collectors.toMap(Recipe::getId, Function.identity()));
        List<Recipe> recipes = recipeIds.stream().filter(recipeMap::containsKey).map(recipeMap::get).collect(Collectors.toList());
        return toPublicVOs(recipes, userId);
    }

    /**
     * 把一批广场菜谱转成出参：批量带上作者信息和"我是否已收藏"，避免逐条查询
     */
    private List<RecipeVO> toPublicVOs(List<Recipe> recipes, Long userId) {
        if (recipes.isEmpty()) {
            return Collections.emptyList();
        }
        Set<Long> authorIds = recipes.stream().map(Recipe::getUserId).collect(Collectors.toSet());
        Map<Long, User> authorMap = userMapper.selectBatchIds(authorIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        Set<Long> favoritedIds = favoriteMapper.selectList(Wrappers.<Favorite>lambdaQuery()
                        .eq(Favorite::getUserId, userId)
                        .in(Favorite::getRecipeId, recipes.stream().map(Recipe::getId).collect(Collectors.toList())))
                .stream().map(Favorite::getRecipeId).collect(Collectors.toSet());
        List<RecipeVO> list = new ArrayList<>();
        for (Recipe recipe : recipes) {
            RecipeVO vo = toVO(recipe, userId, authorMap.get(recipe.getUserId()), false);
            vo.setFavorited(favoritedIds.contains(recipe.getId()));
            list.add(vo);
        }
        return list;
    }

    /**
     * 把别人公开的菜谱复制一份到自己的菜谱里：复制后归自己所有，可以随意修改，也能放进自己的饭局
     */
    @Transactional(rollbackFor = Exception.class)
    public RecipeVO fork(Long id) {
        Long userId = UserContext.currentUserId();

        // 1. 校验：来源必须存在且已公开，不能复制自己的
        Recipe source = recipeMapper.selectById(id);
        if (source == null || !isPublic(source)) {
            throw new BizException("这道菜谱不存在，或作者已取消公开");
        }
        if (source.getUserId().equals(userId)) {
            throw new BizException("这是你自己的菜谱");
        }

        // 2. 同一道菜只复制一次，避免连点产生多份一样的菜谱
        Long existed = recipeMapper.selectCount(Wrappers.<Recipe>lambdaQuery()
                .eq(Recipe::getUserId, userId)
                .eq(Recipe::getSourceRecipeId, id));
        if (existed > 0) {
            throw new BizException("这道菜已经在你的菜谱里了");
        }

        // 3. 复制内容并给来源菜谱的被复制次数 +1
        Recipe copy = copyRecipe(source, userId, userMapper.selectById(source.getUserId()));
        return toVO(copy, userId, null, true);
    }

    /**
     * 一键收录某位作者全部公开的菜谱：已经收录过的跳过，其余每道复制一份到自己名下。
     * 新用户的菜谱是空的，这样可以一次拿到一整套菜，马上就能发起点菜
     */
    @Transactional(rollbackFor = Exception.class)
    public RecipeForkAllVO forkAll(Long authorId) {
        Long userId = UserContext.currentUserId();
        if (authorId.equals(userId)) {
            throw new BizException("这些就是你自己的菜谱");
        }

        // 1. 作者目前在广场上的全部菜谱，按发布先后排，这样分几次收录时顺序是稳定的
        List<Recipe> sources = recipeMapper.selectList(Wrappers.<Recipe>lambdaQuery()
                .eq(Recipe::getUserId, authorId)
                .eq(Recipe::getPublicFlag, PUBLIC_YES)
                .eq(Recipe::getAuditStatus, AUDIT_NORMAL)
                .orderByAsc(Recipe::getId));
        if (sources.isEmpty()) {
            throw new BizException("这位作者目前没有公开的菜谱");
        }

        // 2. 找出我已经收录过的，避免重复
        Set<Long> existed = recipeMapper.selectList(Wrappers.<Recipe>lambdaQuery()
                        .eq(Recipe::getUserId, userId)
                        .in(Recipe::getSourceRecipeId, sources.stream().map(Recipe::getId).collect(Collectors.toList())))
                .stream().map(Recipe::getSourceRecipeId).collect(Collectors.toSet());
        List<Recipe> todo = sources.stream().filter(r -> !existed.contains(r.getId())).collect(Collectors.toList());

        // 3. 逐道复制，单次最多 FORK_ALL_LIMIT 道，超出的留给下一次
        User author = userMapper.selectById(authorId);
        int copied = 0;
        for (Recipe source : todo) {
            if (copied >= FORK_ALL_LIMIT) {
                break;
            }
            copyRecipe(source, userId, author);
            copied++;
        }

        RecipeForkAllVO result = new RecipeForkAllVO();
        result.setCopiedCount(copied);
        result.setExistedCount(existed.size());
        result.setRemainingCount(todo.size() - copied);
        return result;
    }

    /**
     * 把一道公开菜谱复制到指定用户名下，并给来源菜谱的被复制次数 +1。
     * 副本默认不公开，由用户改成自己的版本后再决定是否分享；同时记下出处
     */
    private Recipe copyRecipe(Recipe source, Long userId, User author) {
        LocalDateTime now = LocalDateTime.now();
        Recipe copy = new Recipe();
        copy.setUserId(userId);
        copy.setName(source.getName());
        copy.setCoverUrl(source.getCoverUrl());
        copy.setImages(source.getImages());
        copy.setVideoUrl(source.getVideoUrl());
        copy.setMealTypes(source.getMealTypes());
        copy.setCategory(source.getCategory());
        copy.setIngredients(source.getIngredients());
        copy.setSteps(source.getSteps());
        copy.setRemark(source.getRemark());
        copy.setPublicFlag(PUBLIC_NO);
        copy.setAuditStatus(AUDIT_NORMAL);
        copy.setSourceRecipeId(source.getId());
        copy.setSourceAuthor(author == null ? null : author.getNickname());
        copy.setCreateTime(now);
        copy.setUpdateTime(now);
        recipeMapper.insert(copy);

        // 在数据库里自增，避免并发时少计
        recipeMapper.update(null, Wrappers.<Recipe>lambdaUpdate()
                .eq(Recipe::getId, source.getId())
                .setSql("fork_count = fork_count + 1"));
        return copy;
    }

    public void report(Long id, String reason) {
        Long userId = UserContext.currentUserId();

        // 1. 只能举报广场上别人的菜谱
        Recipe recipe = recipeMapper.selectById(id);
        if (recipe == null || !isPublic(recipe)) {
            throw new BizException("这道菜谱不存在，或已不在广场上");
        }
        if (recipe.getUserId().equals(userId)) {
            throw new BizException("不能举报自己的菜谱");
        }

        // 2. 同一个人对同一道菜已有待处理的举报时不重复记录，直接当作成功，避免刷举报
        Long pending = reportMapper.selectCount(Wrappers.<Report>lambdaQuery()
                .eq(Report::getRecipeId, id)
                .eq(Report::getReporterId, userId)
                .eq(Report::getStatus, REPORT_PENDING));
        if (pending > 0) {
            return;
        }

        // 3. 记录举报，等管理员在后台处理
        Report report = new Report();
        report.setRecipeId(id);
        report.setReporterId(userId);
        report.setReason(reason.trim());
        report.setStatus(REPORT_PENDING);
        report.setCreateTime(LocalDateTime.now());
        reportMapper.insert(report);
    }

    /**
     * 是否在广场上可见：作者选择了公开，并且没有处于待审核或被下架状态
     */
    private boolean isPublic(Recipe recipe) {
        return recipe.getPublicFlag() != null && recipe.getPublicFlag() == PUBLIC_YES
                && (recipe.getAuditStatus() == null || recipe.getAuditStatus() == AUDIT_NORMAL);
    }

    private Recipe getOwnedRecipe(Long id, Long userId) {
        Recipe recipe = recipeMapper.selectById(id);
        if (recipe == null || !recipe.getUserId().equals(userId)) {
            throw new BizException("菜谱不存在或已删除");
        }
        return recipe;
    }

    private RecipeVO toVO(Recipe recipe, Long currentUserId, User author, boolean withContent) {
        RecipeVO vo = new RecipeVO();
        vo.setId(recipe.getId());
        vo.setName(recipe.getName());
        vo.setCoverUrl(recipe.getCoverUrl());
        vo.setCategory(recipe.getCategory());
        vo.setAuthorId(recipe.getUserId());
        vo.setMine(recipe.getUserId().equals(currentUserId));
        vo.setUpdateTime(recipe.getUpdateTime());
        vo.setPublicFlag(recipe.getPublicFlag() != null && recipe.getPublicFlag() == PUBLIC_YES);
        vo.setAuditStatus(recipe.getAuditStatus() == null ? AUDIT_NORMAL : recipe.getAuditStatus());
        vo.setAuditRemark(recipe.getAuditRemark());
        vo.setForkCount(recipe.getForkCount() == null ? 0 : recipe.getForkCount());
        vo.setFavoriteCount(recipe.getFavoriteCount() == null ? 0 : recipe.getFavoriteCount());
        vo.setSourceRecipeId(recipe.getSourceRecipeId());
        vo.setSourceAuthor(recipe.getSourceAuthor());
        vo.setImportSource(recipe.getImportSource());
        vo.setImportedImage(FileService.hasImported(recipe.getImages()) || FileService.hasImported(recipe.getSteps()));
        vo.setMealTypes(StringUtils.hasText(recipe.getMealTypes())
                ? Arrays.stream(recipe.getMealTypes().split(",")).filter(StringUtils::hasText).collect(Collectors.toList())
                : Collections.<String>emptyList());
        if (author != null) {
            vo.setAuthorName(author.getNickname());
            vo.setAuthorAvatar(author.getAvatarUrl());
        }
        List<IngredientDTO> ingredients;
        List<StepDTO> steps;
        List<String> images;
        try {
            ingredients = StringUtils.hasText(recipe.getIngredients())
                    ? objectMapper.readValue(recipe.getIngredients(), new TypeReference<List<IngredientDTO>>() {
            }) : Collections.<IngredientDTO>emptyList();
            steps = StringUtils.hasText(recipe.getSteps())
                    ? objectMapper.readValue(recipe.getSteps(), new TypeReference<List<StepDTO>>() {
            }) : Collections.<StepDTO>emptyList();
            images = StringUtils.hasText(recipe.getImages())
                    ? objectMapper.readValue(recipe.getImages(), new TypeReference<List<String>>() {
            }) : Collections.<String>emptyList();
        } catch (JsonProcessingException e) {
            // 存量数据损坏时不影响列表展示，按空处理
            ingredients = Collections.emptyList();
            steps = Collections.emptyList();
            images = Collections.emptyList();
        }
        // 支持一步多张图之前保存的步骤只有 imageUrl，补成图片列表，小程序统一按列表展示
        for (StepDTO step : steps) {
            if (step.getImages() == null) {
                step.setImages(StringUtils.hasText(step.getImageUrl())
                        ? Collections.singletonList(step.getImageUrl()) : Collections.<String>emptyList());
            }
        }
        vo.setIngredientCount(ingredients.size());
        vo.setStepCount(steps.size());
        // 列表只需要数量；食材和步骤的全文只在详情里返回，菜谱多的时候列表接口不会越来越慢
        if (withContent) {
            vo.setIngredients(ingredients);
            vo.setSteps(steps);
            vo.setRemark(recipe.getRemark());
            vo.setVideoUrl(recipe.getVideoUrl());
            // 原文是给作者自己核对用的，别人看不到
            if (recipe.getUserId().equals(currentUserId)) {
                vo.setSourceText(recipe.getSourceText());
            }
            // 支持多张成品图之前保存的菜谱只有封面，把封面当作唯一的一张图返回
            vo.setImages(images.isEmpty() && StringUtils.hasText(recipe.getCoverUrl())
                    ? Collections.singletonList(recipe.getCoverUrl()) : images);
        } else {
            vo.setIngredientNames(ingredients.stream()
                    .map(i -> i.getName() == null ? "" : i.getName()).collect(Collectors.joining(" ")));
        }
        return vo;
    }
}
