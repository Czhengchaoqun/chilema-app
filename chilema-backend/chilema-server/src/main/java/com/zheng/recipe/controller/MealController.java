package com.zheng.recipe.controller;

import com.zheng.recipe.common.Result;
import com.zheng.recipe.dto.MealCreateRequest;
import com.zheng.recipe.dto.MealDetailVO;
import com.zheng.recipe.dto.MealVO;
import com.zheng.recipe.dto.MemberRemarkRequest;
import com.zheng.recipe.dto.OrderItemRequest;
import com.zheng.recipe.dto.ShoppingItemVO;
import com.zheng.recipe.service.MealService;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * @className MealController
 * @description 饭局拼单接口：发起、进入、点菜、备注、结束
 * @author zhengchaoqun
 * @date 2026/11/27 14:11
 */
@RestController
@RequestMapping("/api/meal")
@RequiredArgsConstructor
public class MealController {

    private final MealService mealService;

    @PostMapping
    public Result<MealVO> create(@Validated @RequestBody MealCreateRequest request) {
        return Result.ok(mealService.create(request));
    }

    /** 取我的常用菜单（长期有效的点菜链接），没有就建一个 */
    @PostMapping("/standing")
    public Result<MealVO> standing() {
        return Result.ok(mealService.standing());
    }

    @GetMapping("/mine")
    public Result<List<MealVO>> mine() {
        return Result.ok(mealService.listMine());
    }

    /** 凭分享码进入饭局并获取点菜全貌，小程序点菜页会定时轮询本接口 */
    @GetMapping("/enter/{shareCode}")
    public Result<MealDetailVO> enter(@PathVariable String shareCode) {
        return Result.ok(mealService.enter(shareCode));
    }

    @PostMapping("/{mealId}/item")
    public Result<MealDetailVO> setItem(@PathVariable Long mealId, @Validated @RequestBody OrderItemRequest request) {
        return Result.ok(mealService.setItem(mealId, request));
    }

    /** 主人同意了一次订阅消息后调用，增加一次"好友点菜"提醒机会 */
    @PostMapping("/{mealId}/subscribe")
    public Result<Void> subscribe(@PathVariable Long mealId) {
        mealService.subscribe(mealId);
        return Result.ok();
    }

    /** 买菜清单：被点的菜用到的食材汇总 */
    @GetMapping("/{mealId}/shopping-list")
    public Result<List<ShoppingItemVO>> shoppingList(@PathVariable Long mealId) {
        return Result.ok(mealService.shoppingList(mealId));
    }

    @PutMapping("/{mealId}/remark")
    public Result<Void> updateRemark(@PathVariable Long mealId, @Validated @RequestBody MemberRemarkRequest request) {
        mealService.updateRemark(mealId, request.getRemark());
        return Result.ok();
    }

    @PostMapping("/{mealId}/close")
    public Result<Void> close(@PathVariable Long mealId) {
        mealService.changeStatus(mealId, MealService.STATUS_CLOSED);
        return Result.ok();
    }

    /** 清空常用菜单里所有人已点的菜，开始新的一轮 */
    @PostMapping("/{mealId}/reset")
    public Result<Void> reset(@PathVariable Long mealId) {
        mealService.reset(mealId);
        return Result.ok();
    }

    /** 发起人解散饭局。只标记为已解散，不删除数据 */
    @DeleteMapping("/{mealId}")
    public Result<Void> dissolve(@PathVariable Long mealId) {
        mealService.dissolve(mealId);
        return Result.ok();
    }

    @PostMapping("/{mealId}/reopen")
    public Result<Void> reopen(@PathVariable Long mealId) {
        mealService.changeStatus(mealId, MealService.STATUS_OPEN);
        return Result.ok();
    }
}
