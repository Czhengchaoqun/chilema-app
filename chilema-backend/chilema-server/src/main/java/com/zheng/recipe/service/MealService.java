package com.zheng.recipe.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zheng.recipe.common.BizException;
import com.zheng.recipe.common.Result;
import com.zheng.recipe.common.UserContext;
import com.zheng.recipe.dto.IngredientDTO;
import com.zheng.recipe.dto.MealCreateRequest;
import com.zheng.recipe.dto.MealDetailVO;
import com.zheng.recipe.dto.MealVO;
import com.zheng.recipe.dto.OrderItemRequest;
import com.zheng.recipe.dto.ShoppingItemVO;
import com.zheng.recipe.entity.Meal;
import com.zheng.recipe.entity.MealMember;
import com.zheng.recipe.entity.MealOrderItem;
import com.zheng.recipe.entity.MealRecipe;
import com.zheng.recipe.entity.Recipe;
import com.zheng.recipe.entity.User;
import com.zheng.recipe.mapper.MealMapper;
import com.zheng.recipe.mapper.MealMemberMapper;
import com.zheng.recipe.mapper.MealOrderItemMapper;
import com.zheng.recipe.mapper.MealRecipeMapper;
import com.zheng.recipe.mapper.RecipeMapper;
import com.zheng.recipe.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static com.zheng.recipe.common.BizConstants.MEAL_NORMAL;
import static com.zheng.recipe.common.BizConstants.MEAL_STANDING;

/**
 * @className MealService
 * @description 饭局拼单：发起饭局、好友凭分享码加入并点菜、汇总所有人的点菜结果
 * @author zhengchaoqun
 * @date 2026/11/27 14:11
 */
@Service
@RequiredArgsConstructor
public class MealService {

    public static final String STATUS_OPEN = "OPEN";
    public static final String STATUS_CLOSED = "CLOSED";
    public static final String STATUS_DISSOLVED = "DISSOLVED";

    private final MealMapper mealMapper;

    private final MealRecipeMapper mealRecipeMapper;

    private final MealMemberMapper mealMemberMapper;

    private final MealOrderItemMapper mealOrderItemMapper;

    private final RecipeMapper recipeMapper;

    private final UserMapper userMapper;

    private final ContentSecurityService contentSecurityService;

    private final MealNotifyService mealNotifyService;

    private final ObjectMapper objectMapper;

    /** 识别"2个""500 g""1.5斤"这类"数字 + 单位"的用量，这样的用量可以按份数相加 */
    private static final Pattern AMOUNT_PATTERN = Pattern.compile("^\\s*(\\d+(?:\\.\\d+)?)\\s*(.*?)\\s*$");

    @Transactional(rollbackFor = Exception.class)
    public MealVO create(MealCreateRequest request) {
        Long userId = UserContext.currentUserId();

        // 1. 校验所选菜品都是本人的菜谱（去重后数量要对得上），防止把别人的菜谱挂到自己的饭局
        Set<Long> recipeIds = new LinkedHashSet<>(request.getRecipeIds());
        Long ownedCount = recipeMapper.selectCount(Wrappers.<Recipe>lambdaQuery()
                .eq(Recipe::getUserId, userId)
                .in(Recipe::getId, recipeIds));
        if (ownedCount != recipeIds.size()) {
            throw new BizException("所选菜品中有不存在或已删除的菜谱，请刷新后重选");
        }

        // 2. 饭局名称、时间、说明会展示给好友，明确违规的不允许提交
        contentSecurityService.assertTextSafe(userId,
                request.getTitle() + "\n" + (request.getMealTime() == null ? "" : request.getMealTime())
                        + "\n" + (request.getRemark() == null ? "" : request.getRemark()));

        // 3. 创建饭局，分享码用随机串，好友只能凭分享进入
        Meal meal = new Meal();
        meal.setOwnerId(userId);
        meal.setTitle(request.getTitle().trim());
        meal.setMealTime(request.getMealTime());
        meal.setRemark(request.getRemark());
        meal.setStatus(STATUS_OPEN);
        meal.setShareCode(UUID.randomUUID().toString().replace("-", "").substring(0, 16));
        // 发起时如果同意了订阅消息，先记一次提醒机会
        meal.setNotifyQuota(Boolean.TRUE.equals(request.getSubscribed()) ? 1 : 0);
        meal.setStanding(MEAL_NORMAL);
        meal.setCreateTime(LocalDateTime.now());
        mealMapper.insert(meal);

        // 4. 保存菜单范围
        for (Long recipeId : recipeIds) {
            MealRecipe mealRecipe = new MealRecipe();
            mealRecipe.setMealId(meal.getId());
            mealRecipe.setRecipeId(recipeId);
            mealRecipeMapper.insert(mealRecipe);
        }

        // 5. 发起人自动成为参与人，自己也可以点菜
        MealMember member = new MealMember();
        member.setMealId(meal.getId());
        member.setUserId(userId);
        member.setJoinTime(LocalDateTime.now());
        mealMemberMapper.insert(member);

        MealVO vo = new MealVO();
        vo.setId(meal.getId());
        vo.setTitle(meal.getTitle());
        vo.setMealTime(meal.getMealTime());
        vo.setStatus(meal.getStatus());
        vo.setShareCode(meal.getShareCode());
        vo.setOwner(true);
        vo.setMemberCount(1);
        vo.setCreateTime(meal.getCreateTime());
        return vo;
    }

    /**
     * 取我的常用菜单，没有就建一个。常用菜单是一个长期有效的点菜链接：菜单就是我的全部菜谱，
     * 发给家人或对象后，对方随时进来点，不用每次都新建饭局
     */
    @Transactional(rollbackFor = Exception.class)
    public MealVO standing() {
        Long userId = UserContext.currentUserId();

        // 1. 已经有了就直接用
        Meal meal = mealMapper.selectOne(Wrappers.<Meal>lambdaQuery()
                .eq(Meal::getOwnerId, userId)
                .eq(Meal::getStanding, MEAL_STANDING)
                .orderByAsc(Meal::getId)
                .last("limit 1"));

        // 2. 没有就新建。名称只是占位，展示时会换成"某某的常用菜单"，这样主人改了昵称也跟着变
        if (meal == null) {
            LocalDateTime now = LocalDateTime.now();
            meal = new Meal();
            meal.setOwnerId(userId);
            meal.setTitle("常用菜单");
            meal.setStatus(STATUS_OPEN);
            meal.setShareCode(UUID.randomUUID().toString().replace("-", "").substring(0, 16));
            meal.setNotifyQuota(0);
            meal.setStanding(MEAL_STANDING);
            meal.setCreateTime(now);
            mealMapper.insert(meal);

            MealMember member = new MealMember();
            member.setMealId(meal.getId());
            member.setUserId(userId);
            member.setJoinTime(now);
            mealMemberMapper.insert(member);
        }

        MealVO vo = new MealVO();
        vo.setId(meal.getId());
        vo.setTitle(meal.getTitle());
        vo.setStatus(meal.getStatus());
        vo.setShareCode(meal.getShareCode());
        vo.setStanding(true);
        vo.setOwner(true);
        vo.setCreateTime(meal.getCreateTime());
        return vo;
    }

    public List<MealVO> listMine() {
        Long userId = UserContext.currentUserId();

        // 1. 我发起的和我参与的饭局（发起人也在参与人表里，所以查参与人表即可）
        List<Long> mealIds = mealMemberMapper.selectList(
                        Wrappers.<MealMember>lambdaQuery().eq(MealMember::getUserId, userId))
                .stream().map(MealMember::getMealId).collect(Collectors.toList());
        if (mealIds.isEmpty()) {
            return Collections.emptyList();
        }
        // 按创建时间从新到旧排，已解散的也留在列表里，由小程序标成"已解散"
        List<Meal> meals = mealMapper.selectList(Wrappers.<Meal>lambdaQuery()
                .in(Meal::getId, mealIds)
                .orderByDesc(Meal::getCreateTime)
                .orderByDesc(Meal::getId));

        // 2. 批量查出人数、已点份数、发起人昵称，避免逐个饭局查询
        Map<Long, Long> memberCountMap = mealMemberMapper.selectList(
                        Wrappers.<MealMember>lambdaQuery().in(MealMember::getMealId, mealIds))
                .stream().collect(Collectors.groupingBy(MealMember::getMealId, Collectors.counting()));
        Map<Long, Integer> totalCountMap = mealOrderItemMapper.selectList(
                        Wrappers.<MealOrderItem>lambdaQuery().in(MealOrderItem::getMealId, mealIds))
                .stream().collect(Collectors.groupingBy(MealOrderItem::getMealId,
                        Collectors.summingInt(MealOrderItem::getQuantity)));
        Set<Long> ownerIds = meals.stream().map(Meal::getOwnerId).collect(Collectors.toSet());
        Map<Long, User> ownerMap = userMapper.selectBatchIds(ownerIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));

        // 3. 组装
        List<MealVO> result = new ArrayList<>();
        for (Meal meal : meals) {
            MealVO vo = new MealVO();
            User owner = ownerMap.get(meal.getOwnerId());
            vo.setId(meal.getId());
            vo.setStanding(isStanding(meal));
            vo.setTitle(displayTitle(meal, owner));
            vo.setMealTime(meal.getMealTime());
            vo.setStatus(meal.getStatus());
            vo.setShareCode(meal.getShareCode());
            vo.setOwner(meal.getOwnerId().equals(userId));
            vo.setOwnerName(owner == null ? "" : owner.getNickname());
            vo.setMemberCount(memberCountMap.getOrDefault(meal.getId(), 0L).intValue());
            vo.setTotalCount(totalCountMap.getOrDefault(meal.getId(), 0));
            vo.setCreateTime(meal.getCreateTime());
            result.add(vo);
        }
        return result;
    }

    /**
     * 好友凭分享码进入饭局：首次进入自动成为参与人，之后小程序会定时调用本接口同步所有人的点菜情况
     */
    public MealDetailVO enter(String shareCode) {
        Long userId = UserContext.currentUserId();

        // 1. 按分享码找饭局
        Meal meal = mealMapper.selectOne(Wrappers.<Meal>lambdaQuery().eq(Meal::getShareCode, shareCode));
        if (meal == null) {
            throw new BizException(Result.CODE_NOT_FOUND, "没有找到这个饭局");
        }

        // 2. 首次进入则加入饭局。已解散的饭局不再接受新成员，只有原来的参与人还能进来看当时的记录
        Long joined = mealMemberMapper.selectCount(Wrappers.<MealMember>lambdaQuery()
                .eq(MealMember::getMealId, meal.getId())
                .eq(MealMember::getUserId, userId));
        if (joined == 0) {
            if (STATUS_DISSOLVED.equals(meal.getStatus())) {
                throw new BizException(Result.CODE_NOT_FOUND, "这个饭局已经被发起人解散了");
            }
            MealMember member = new MealMember();
            member.setMealId(meal.getId());
            member.setUserId(userId);
            member.setJoinTime(LocalDateTime.now());
            try {
                mealMemberMapper.insert(member);
            } catch (DuplicateKeyException e) {
                // 页面加载和轮询可能并发进入，唯一索引冲突说明已加入，忽略即可
            }
        }

        // 3. 返回最新的点菜全貌
        return buildDetail(meal, userId);
    }

    public MealDetailVO setItem(Long mealId, OrderItemRequest request) {
        Long userId = UserContext.currentUserId();

        // 1. 校验：是参与人、饭局仍在点菜中、这道菜在本次菜单内
        Meal meal = requireMember(mealId, userId);
        if (!STATUS_OPEN.equals(meal.getStatus())) {
            throw new BizException(STATUS_DISSOLVED.equals(meal.getStatus()) ? "饭局已解散，不能再点菜了" : "点菜已结束，不能再修改了");
        }
        // 常用菜单的范围是主人的全部菜谱；普通饭局的范围是发起时选的那几道
        Long inMenu = isStanding(meal)
                ? recipeMapper.selectCount(Wrappers.<Recipe>lambdaQuery()
                .eq(Recipe::getId, request.getRecipeId())
                .eq(Recipe::getUserId, meal.getOwnerId()))
                : mealRecipeMapper.selectCount(Wrappers.<MealRecipe>lambdaQuery()
                .eq(MealRecipe::getMealId, mealId)
                .eq(MealRecipe::getRecipeId, request.getRecipeId()));
        if (inMenu == 0) {
            throw new BizException("这道菜不在本次菜单里");
        }

        // 2. 把"我对这道菜的份数"设置为目标值。接口传的是最终份数而不是加减量，重复提交或乱序到达都不会算错
        MealOrderItem item = mealOrderItemMapper.selectOne(Wrappers.<MealOrderItem>lambdaQuery()
                .eq(MealOrderItem::getMealId, mealId)
                .eq(MealOrderItem::getUserId, userId)
                .eq(MealOrderItem::getRecipeId, request.getRecipeId()));
        LocalDateTime now = LocalDateTime.now();
        // 记下改动前我在这个饭局里有没有点过菜，用于第 3 步判断是不是"第一次点菜"
        boolean orderedBefore = mealOrderItemMapper.selectCount(Wrappers.<MealOrderItem>lambdaQuery()
                .eq(MealOrderItem::getMealId, mealId)
                .eq(MealOrderItem::getUserId, userId)) > 0;
        if (request.getQuantity() == 0) {
            // 2.1 份数为 0：取消这道菜
            if (item != null) {
                mealOrderItemMapper.deleteById(item.getId());
            }
        } else if (item != null) {
            // 2.2 已点过：更新份数
            item.setQuantity(request.getQuantity());
            item.setUpdateTime(now);
            mealOrderItemMapper.updateById(item);
        } else {
            // 2.3 第一次点：新增；快速连点导致并发新增时由唯一索引兜底，冲突后改为更新
            item = new MealOrderItem();
            item.setMealId(mealId);
            item.setUserId(userId);
            item.setRecipeId(request.getRecipeId());
            item.setQuantity(request.getQuantity());
            item.setCreateTime(now);
            item.setUpdateTime(now);
            try {
                mealOrderItemMapper.insert(item);
            } catch (DuplicateKeyException e) {
                mealOrderItemMapper.update(null, Wrappers.<MealOrderItem>lambdaUpdate()
                        .eq(MealOrderItem::getMealId, mealId)
                        .eq(MealOrderItem::getUserId, userId)
                        .eq(MealOrderItem::getRecipeId, request.getRecipeId())
                        .set(MealOrderItem::getQuantity, request.getQuantity())
                        .set(MealOrderItem::getUpdateTime, now));
            }
        }

        // 3. 好友在这个饭局里第一次点菜时提醒主人。之后的加减菜不再提醒，避免打扰；主人自己点菜也不提醒
        if (!orderedBefore && request.getQuantity() > 0 && !meal.getOwnerId().equals(userId)) {
            mealNotifyService.notifyOwner(meal, userMapper.selectById(userId));
        }

        // 4. 返回最新全貌，小程序直接刷新页面
        return buildDetail(meal, userId);
    }

    /**
     * 主人在小程序里同意了一次"好友点菜"订阅消息，增加一次提醒机会
     */
    public void subscribe(Long mealId) {
        Meal meal = mealMapper.selectById(mealId);
        if (meal == null || !meal.getOwnerId().equals(UserContext.currentUserId())) {
            throw new BizException("只有发起人可以开启提醒");
        }
        mealNotifyService.addQuota(mealId);
    }

    /**
     * 买菜清单：把饭局里被点的菜用到的食材合并起来，同名食材放在一起
     */
    public List<ShoppingItemVO> shoppingList(Long mealId) {
        requireMember(mealId, UserContext.currentUserId());

        // 1. 统计每道菜一共被点了几份
        Map<Long, Integer> quantityByRecipe = mealOrderItemMapper.selectList(
                        Wrappers.<MealOrderItem>lambdaQuery().eq(MealOrderItem::getMealId, mealId))
                .stream().collect(Collectors.groupingBy(MealOrderItem::getRecipeId, LinkedHashMap::new,
                        Collectors.summingInt(MealOrderItem::getQuantity)));
        if (quantityByRecipe.isEmpty()) {
            return Collections.emptyList();
        }

        // 2. 逐道菜、逐样食材归并。同名食材里，能识别成"数字 + 单位"的按单位相加，其余原样列出
        Map<String, List<String>> detailsByName = new LinkedHashMap<>();
        Map<String, Map<String, Double>> sumsByName = new LinkedHashMap<>();
        Set<String> unmergeable = new LinkedHashSet<>();
        for (Recipe recipe : recipeMapper.selectBatchIds(quantityByRecipe.keySet())) {
            int quantity = quantityByRecipe.get(recipe.getId());
            List<IngredientDTO> ingredients;
            try {
                ingredients = StringUtils.hasText(recipe.getIngredients())
                        ? objectMapper.readValue(recipe.getIngredients(), new TypeReference<List<IngredientDTO>>() {
                }) : Collections.<IngredientDTO>emptyList();
            } catch (JsonProcessingException e) {
                // 个别菜谱的食材数据损坏时跳过这道菜，不影响其余食材
                continue;
            }
            for (IngredientDTO ingredient : ingredients) {
                String name = ingredient.getName().trim();
                String amount = ingredient.getAmount() == null ? "" : ingredient.getAmount().trim();
                detailsByName.computeIfAbsent(name, k -> new ArrayList<>())
                        .add(recipe.getName() + " ×" + quantity + (amount.isEmpty() ? "" : "：" + amount));
                Matcher matcher = AMOUNT_PATTERN.matcher(amount);
                if (matcher.matches()) {
                    sumsByName.computeIfAbsent(name, k -> new LinkedHashMap<>())
                            .merge(matcher.group(2), Double.parseDouble(matcher.group(1)) * quantity, Double::sum);
                } else if (!amount.isEmpty()) {
                    // "适量""少许"这类写法没法相加，这样食材就不给合计，让用户看明细
                    unmergeable.add(name);
                }
            }
        }

        // 3. 组装清单
        List<ShoppingItemVO> result = new ArrayList<>();
        for (Map.Entry<String, List<String>> entry : detailsByName.entrySet()) {
            ShoppingItemVO item = new ShoppingItemVO();
            item.setName(entry.getKey());
            item.setDetails(entry.getValue());
            Map<String, Double> sums = sumsByName.get(entry.getKey());
            if (sums != null && !unmergeable.contains(entry.getKey())) {
                // 整数不带小数点，"3.0 个"写成"3 个"
                item.setTotal(sums.entrySet().stream()
                        .map(e -> (e.getValue() == Math.floor(e.getValue()) ? String.valueOf(e.getValue().longValue())
                                : String.valueOf(Math.round(e.getValue() * 10) / 10.0)) + (e.getKey().isEmpty() ? "" : " " + e.getKey()))
                        .collect(Collectors.joining(" + ")));
            }
            result.add(item);
        }
        return result;
    }

    public void updateRemark(Long mealId, String remark) {
        Long userId = UserContext.currentUserId();
        requireMember(mealId, userId);
        // 备注会展示给饭局里的其他人，明确违规的不允许提交
        contentSecurityService.assertTextSafe(userId, remark);
        mealMemberMapper.update(null, Wrappers.<MealMember>lambdaUpdate()
                .eq(MealMember::getMealId, mealId)
                .eq(MealMember::getUserId, userId)
                .set(MealMember::getRemark, remark));
    }

    public void changeStatus(Long mealId, String status) {
        // 只有发起人可以结束或重新开放点菜
        Meal meal = mealMapper.selectById(mealId);
        if (meal == null || !meal.getOwnerId().equals(UserContext.currentUserId())) {
            throw new BizException("只有发起人可以操作");
        }
        // 解散是终态，不能再结束或重新开放
        if (STATUS_DISSOLVED.equals(meal.getStatus())) {
            throw new BizException("饭局已解散，不能再操作了");
        }
        // 常用菜单长期有效，没有"结束"一说；想重新开始用"清空已点"
        if (isStanding(meal)) {
            throw new BizException("常用菜单一直开放，不需要结束");
        }
        // 只更新状态这一列：整行回写会把刚被并发扣减的提醒次数覆盖回去
        mealMapper.update(null, Wrappers.<Meal>lambdaUpdate().eq(Meal::getId, mealId).set(Meal::getStatus, status));
    }

    /**
     * 发起人解散饭局：只把状态标记为"已解散"，菜单和点菜记录都保留。解散后不能再点菜、不能重新开放，
     * 也不再接受新成员；原来的参与人仍能在自己的饭局列表里看到它，管理后台也能查到
     */
    public void dissolve(Long mealId) {
        // 1. 只有发起人可以解散
        Meal meal = mealMapper.selectById(mealId);
        if (meal == null) {
            throw new BizException(Result.CODE_NOT_FOUND, "没有找到这个饭局");
        }
        if (!meal.getOwnerId().equals(UserContext.currentUserId())) {
            throw new BizException("只有发起人可以解散饭局");
        }
        if (isStanding(meal)) {
            throw new BizException("常用菜单不能解散，不想用了不再分享即可");
        }

        // 2. 已经解散过的直接当作成功，连点两次不报错
        if (STATUS_DISSOLVED.equals(meal.getStatus())) {
            return;
        }

        // 3. 只更新状态这一列，原因同 changeStatus：整行回写会覆盖并发扣减的提醒次数
        mealMapper.update(null, Wrappers.<Meal>lambdaUpdate()
                .eq(Meal::getId, mealId)
                .set(Meal::getStatus, STATUS_DISSOLVED));
    }

    /**
     * 清空常用菜单里所有人已点的菜，开始新的一轮（比如今天的吃完了，明天重新点）。
     * 参与人和各自的口味备注保留，忌口这类信息不用每次重填
     */
    public void reset(Long mealId) {
        Meal meal = mealMapper.selectById(mealId);
        if (meal == null || !meal.getOwnerId().equals(UserContext.currentUserId())) {
            throw new BizException("只有菜单的主人可以清空");
        }
        if (!isStanding(meal)) {
            throw new BizException("只有常用菜单可以清空重点");
        }
        mealOrderItemMapper.delete(Wrappers.<MealOrderItem>lambdaQuery().eq(MealOrderItem::getMealId, mealId));
    }

    private boolean isStanding(Meal meal) {
        return meal.getStanding() != null && meal.getStanding() == MEAL_STANDING;
    }

    /** 展示用的名称：常用菜单显示成"某某的常用菜单"，普通饭局用发起时填的名称 */
    private String displayTitle(Meal meal, User owner) {
        return isStanding(meal) ? (owner == null ? "" : owner.getNickname()) + "的常用菜单" : meal.getTitle();
    }

    private Meal requireMember(Long mealId, Long userId) {
        Meal meal = mealMapper.selectById(mealId);
        if (meal == null) {
            throw new BizException(Result.CODE_NOT_FOUND, "没有找到这个饭局");
        }
        Long joined = mealMemberMapper.selectCount(Wrappers.<MealMember>lambdaQuery()
                .eq(MealMember::getMealId, mealId)
                .eq(MealMember::getUserId, userId));
        if (joined == 0) {
            throw new BizException("你还没有加入这个饭局");
        }
        return meal;
    }

    private MealDetailVO buildDetail(Meal meal, Long userId) {
        // 1. 查菜单（已被主人删除的菜谱会被逻辑删除过滤掉，不再展示）
        List<Recipe> recipes;
        if (isStanding(meal)) {
            // 1.1 常用菜单：主人现有的全部菜谱，主人新加的菜会自动出现在菜单里
            recipes = recipeMapper.selectList(Wrappers.<Recipe>lambdaQuery()
                    .eq(Recipe::getUserId, meal.getOwnerId())
                    .orderByAsc(Recipe::getCategory)
                    .orderByAsc(Recipe::getId));
        } else {
            // 1.2 普通饭局：发起时选的那几道
            List<Long> recipeIds = mealRecipeMapper.selectList(
                            Wrappers.<MealRecipe>lambdaQuery().eq(MealRecipe::getMealId, meal.getId()))
                    .stream().map(MealRecipe::getRecipeId).collect(Collectors.toList());
            recipes = recipeIds.isEmpty() ? Collections.<Recipe>emptyList()
                    : recipeMapper.selectList(Wrappers.<Recipe>lambdaQuery()
                    .in(Recipe::getId, recipeIds)
                    .orderByAsc(Recipe::getCategory)
                    .orderByAsc(Recipe::getId));
        }
        Map<Long, Recipe> recipeMap = recipes.stream().collect(Collectors.toMap(Recipe::getId, Function.identity()));

        // 2. 查参与人及其用户信息
        List<MealMember> members = mealMemberMapper.selectList(Wrappers.<MealMember>lambdaQuery()
                .eq(MealMember::getMealId, meal.getId())
                .orderByAsc(MealMember::getId));
        Set<Long> userIds = members.stream().map(MealMember::getUserId).collect(Collectors.toSet());
        userIds.add(meal.getOwnerId());
        Map<Long, User> userMap = userMapper.selectBatchIds(userIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));

        // 3. 查所有点菜记录，剔除菜谱已被删除的记录，保证"按菜品"和"按人"两个视角数量一致
        List<MealOrderItem> items = mealOrderItemMapper.selectList(Wrappers.<MealOrderItem>lambdaQuery()
                        .eq(MealOrderItem::getMealId, meal.getId())
                        .orderByAsc(MealOrderItem::getId))
                .stream().filter(i -> recipeMap.containsKey(i.getRecipeId())).collect(Collectors.toList());

        // 4. 按菜品汇总：每道菜被谁点了几份
        Map<Long, List<MealOrderItem>> itemsByRecipe = items.stream()
                .collect(Collectors.groupingBy(MealOrderItem::getRecipeId));
        List<MealDetailVO.Dish> menu = new ArrayList<>();
        for (Recipe recipe : recipes) {
            MealDetailVO.Dish dish = new MealDetailVO.Dish();
            dish.setRecipeId(recipe.getId());
            dish.setName(recipe.getName());
            dish.setCoverUrl(recipe.getCoverUrl());
            dish.setCategory(recipe.getCategory());
            try {
                List<IngredientDTO> ingredients = StringUtils.hasText(recipe.getIngredients())
                        ? objectMapper.readValue(recipe.getIngredients(), new TypeReference<List<IngredientDTO>>() {
                }) : Collections.<IngredientDTO>emptyList();
                dish.setIngredientNames(ingredients.stream()
                        .map(i -> i.getName() == null ? "" : i.getName()).collect(Collectors.joining(" ")));
            } catch (JsonProcessingException e) {
                // 食材数据损坏时当作没有食材，只影响忌口提示，不影响点菜
                dish.setIngredientNames("");
            }
            List<MealDetailVO.Orderer> orderers = new ArrayList<>();
            int total = 0;
            for (MealOrderItem item : itemsByRecipe.getOrDefault(recipe.getId(), Collections.<MealOrderItem>emptyList())) {
                User user = userMap.get(item.getUserId());
                MealDetailVO.Orderer orderer = new MealDetailVO.Orderer();
                orderer.setUserId(item.getUserId());
                orderer.setNickname(user == null ? "" : user.getNickname());
                orderer.setAvatarUrl(user == null ? null : user.getAvatarUrl());
                orderer.setQuantity(item.getQuantity());
                orderers.add(orderer);
                total += item.getQuantity();
                if (item.getUserId().equals(userId)) {
                    dish.setMyQuantity(item.getQuantity());
                }
            }
            dish.setOrderedBy(orderers);
            dish.setTotalQuantity(total);
            menu.add(dish);
        }

        // 5. 按人汇总：每个人点了哪些菜、口味备注
        Map<Long, List<MealOrderItem>> itemsByUser = items.stream()
                .collect(Collectors.groupingBy(MealOrderItem::getUserId));
        List<MealDetailVO.Member> memberVOs = new ArrayList<>();
        String myRemark = null;
        for (MealMember member : members) {
            User user = userMap.get(member.getUserId());
            MealDetailVO.Member memberVO = new MealDetailVO.Member();
            memberVO.setUserId(member.getUserId());
            memberVO.setNickname(user == null ? "" : user.getNickname());
            memberVO.setAvatarUrl(user == null ? null : user.getAvatarUrl());
            memberVO.setRemark(member.getRemark());
            memberVO.setOwner(member.getUserId().equals(meal.getOwnerId()));
            List<MealDetailVO.MemberDish> dishes = new ArrayList<>();
            int count = 0;
            for (MealOrderItem item : itemsByUser.getOrDefault(member.getUserId(), Collections.<MealOrderItem>emptyList())) {
                MealDetailVO.MemberDish memberDish = new MealDetailVO.MemberDish();
                memberDish.setName(recipeMap.get(item.getRecipeId()).getName());
                memberDish.setQuantity(item.getQuantity());
                dishes.add(memberDish);
                count += item.getQuantity();
            }
            memberVO.setDishes(dishes);
            memberVO.setItemCount(count);
            memberVOs.add(memberVO);
            if (member.getUserId().equals(userId)) {
                myRemark = member.getRemark();
            }
        }

        // 6. 组装饭局信息
        User owner = userMap.get(meal.getOwnerId());
        MealDetailVO vo = new MealDetailVO();
        vo.setId(meal.getId());
        vo.setStanding(isStanding(meal));
        vo.setTitle(displayTitle(meal, owner));
        vo.setMealTime(meal.getMealTime());
        vo.setRemark(meal.getRemark());
        vo.setStatus(meal.getStatus());
        vo.setShareCode(meal.getShareCode());
        vo.setOwnerName(owner == null ? "" : owner.getNickname());
        vo.setOwnerAvatar(owner == null ? null : owner.getAvatarUrl());
        vo.setOwner(meal.getOwnerId().equals(userId));
        vo.setMyRemark(myRemark);
        vo.setTotalCount(items.stream().mapToInt(MealOrderItem::getQuantity).sum());
        vo.setNotifyOn(meal.getNotifyQuota() != null && meal.getNotifyQuota() > 0);
        vo.setMenu(menu);
        vo.setMembers(memberVOs);
        return vo;
    }
}
