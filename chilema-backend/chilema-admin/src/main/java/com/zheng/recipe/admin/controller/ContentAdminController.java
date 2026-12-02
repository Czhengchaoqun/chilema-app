package com.zheng.recipe.admin.controller;

import com.zheng.recipe.admin.config.AdminPermission;
import com.zheng.recipe.admin.config.RequirePermission;
import com.zheng.recipe.admin.dto.AdminDashboardVO;
import com.zheng.recipe.admin.dto.AdminFeedbackVO;
import com.zheng.recipe.admin.dto.AdminImageVO;
import com.zheng.recipe.admin.dto.AdminMealDetailVO;
import com.zheng.recipe.admin.dto.AdminMealVO;
import com.zheng.recipe.admin.dto.AdminReasonRequest;
import com.zheng.recipe.admin.dto.AdminRecipeVO;
import com.zheng.recipe.admin.dto.AdminReportVO;
import com.zheng.recipe.admin.dto.AdminUserVO;
import com.zheng.recipe.admin.dto.PageVO;
import com.zheng.recipe.admin.service.ContentAdminService;
import com.zheng.recipe.common.Result;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * @className ContentAdminController
 * @description 内容管理接口：仪表盘、菜谱、举报、图片、饭局、小程序用户
 * @author zhengchaoqun
 * @date 2026/11/27 16:17
 */
@RestController
@RequestMapping("/admin/api")
@RequiredArgsConstructor
public class ContentAdminController {

    private final ContentAdminService contentAdminService;

    @GetMapping("/dashboard")
    @RequirePermission(AdminPermission.DASHBOARD)
    public Result<AdminDashboardVO> dashboard() {
        return Result.ok(contentAdminService.dashboard());
    }

    @GetMapping("/recipes")
    @RequirePermission(AdminPermission.RECIPE)
    public Result<PageVO<AdminRecipeVO>> recipes(@RequestParam(required = false) Integer auditStatus,
                                                 @RequestParam(required = false) String keyword,
                                                 @RequestParam(defaultValue = "1") Integer page) {
        return Result.ok(contentAdminService.listRecipes(auditStatus, keyword, page));
    }

    @PostMapping("/recipes/{id}/takedown")
    @RequirePermission(AdminPermission.RECIPE)
    public Result<Void> takedown(@PathVariable Long id, @Validated @RequestBody AdminReasonRequest request) {
        contentAdminService.takedownRecipe(id, request.getReason());
        return Result.ok();
    }

    @PostMapping("/recipes/{id}/approve")
    @RequirePermission(AdminPermission.RECIPE)
    public Result<Void> approve(@PathVariable Long id) {
        contentAdminService.approveRecipe(id);
        return Result.ok();
    }

    @GetMapping("/reports")
    @RequirePermission(AdminPermission.REPORT)
    public Result<PageVO<AdminReportVO>> reports(@RequestParam(required = false) Integer status,
                                                 @RequestParam(defaultValue = "1") Integer page) {
        return Result.ok(contentAdminService.listReports(status, page));
    }

    @PostMapping("/reports/{id}/dismiss")
    @RequirePermission(AdminPermission.REPORT)
    public Result<Void> dismissReport(@PathVariable Long id) {
        contentAdminService.dismissReport(id);
        return Result.ok();
    }

    /** 在举报页直接下架被举报的菜谱：只需要举报处理权限，不要求同时拥有菜谱管理权限 */
    @PostMapping("/reports/recipes/{recipeId}/takedown")
    @RequirePermission(AdminPermission.REPORT)
    public Result<Void> takedownReported(@PathVariable Long recipeId, @Validated @RequestBody AdminReasonRequest request) {
        contentAdminService.takedownRecipe(recipeId, request.getReason());
        return Result.ok();
    }

    @GetMapping("/images")
    @RequirePermission(AdminPermission.IMAGE)
    public Result<PageVO<AdminImageVO>> images(@RequestParam(required = false) String status,
                                               @RequestParam(defaultValue = "1") Integer page) {
        return Result.ok(contentAdminService.listImages(status, page));
    }

    @PostMapping("/images/{id}/pass")
    @RequirePermission(AdminPermission.IMAGE)
    public Result<Void> passImage(@PathVariable Long id) {
        contentAdminService.passImage(id);
        return Result.ok();
    }

    @PostMapping("/images/{id}/delete")
    @RequirePermission(AdminPermission.IMAGE)
    public Result<Void> deleteImage(@PathVariable Long id) {
        contentAdminService.deleteImage(id);
        return Result.ok();
    }

    @GetMapping("/meals")
    @RequirePermission(AdminPermission.MEAL)
    public Result<PageVO<AdminMealVO>> meals(@RequestParam(required = false) String status,
                                             @RequestParam(required = false) String keyword,
                                             @RequestParam(defaultValue = "1") Integer page) {
        return Result.ok(contentAdminService.listMeals(status, keyword, page));
    }

    /** 一个饭局的点菜清单 */
    @GetMapping("/meals/{id}")
    @RequirePermission(AdminPermission.MEAL)
    public Result<AdminMealDetailVO> mealDetail(@PathVariable Long id) {
        return Result.ok(contentAdminService.mealDetail(id));
    }

    @GetMapping("/users")
    @RequirePermission(AdminPermission.WX_USER)
    public Result<PageVO<AdminUserVO>> users(@RequestParam(required = false) String keyword,
                                             @RequestParam(defaultValue = "1") Integer page) {
        return Result.ok(contentAdminService.listUsers(keyword, page));
    }

    @PostMapping("/users/{id}/ban")
    @RequirePermission(AdminPermission.WX_USER)
    public Result<Void> ban(@PathVariable Long id) {
        contentAdminService.banUser(id);
        return Result.ok();
    }

    @PostMapping("/users/{id}/unban")
    @RequirePermission(AdminPermission.WX_USER)
    public Result<Void> unban(@PathVariable Long id) {
        contentAdminService.unbanUser(id);
        return Result.ok();
    }

    @GetMapping("/feedbacks")
    @RequirePermission(AdminPermission.FEEDBACK)
    public Result<PageVO<AdminFeedbackVO>> feedbacks(@RequestParam(required = false) Integer status,
                                                     @RequestParam(defaultValue = "1") Integer page) {
        return Result.ok(contentAdminService.listFeedbacks(status, page));
    }

    @PostMapping("/feedbacks/{id}/handle")
    @RequirePermission(AdminPermission.FEEDBACK)
    public Result<Void> handleFeedback(@PathVariable Long id) {
        contentAdminService.handleFeedback(id);
        return Result.ok();
    }
}
