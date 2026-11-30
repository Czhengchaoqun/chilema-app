package com.zheng.recipe.controller;

import com.zheng.recipe.common.Result;
import com.zheng.recipe.dto.RecipeBatchRequest;
import com.zheng.recipe.dto.RecipeBatchResultVO;
import com.zheng.recipe.dto.RecipeForkAllVO;
import com.zheng.recipe.dto.RecipeImportVO;
import com.zheng.recipe.dto.ImportLinkRequest;
import com.zheng.recipe.dto.RecipeDraft;
import com.zheng.recipe.dto.RecipeSaveRequest;
import com.zheng.recipe.dto.RecipeVO;
import com.zheng.recipe.dto.RecognizeImagesRequest;
import com.zheng.recipe.dto.RecognizeTextRequest;
import com.zheng.recipe.dto.ReportRequest;
import com.zheng.recipe.service.RecipeImportService;
import com.zheng.recipe.service.RecipeRecognizeService;
import com.zheng.recipe.service.RecipeService;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * @className RecipeController
 * @description 菜谱增删改查及智能识别接口
 * @author zhengchaoqun
 * @date 2026/11/27 14:11
 */
@RestController
@RequestMapping("/api/recipe")
@RequiredArgsConstructor
public class RecipeController {

    private final RecipeService recipeService;

    private final RecipeRecognizeService recipeRecognizeService;

    private final RecipeImportService recipeImportService;

    /** 新增或修改，请求体带 id 即为修改 */
    @PostMapping
    public Result<RecipeVO> save(@Validated @RequestBody RecipeSaveRequest request) {
        return Result.ok(recipeService.save(request));
    }

    /** 批量公开、取消公开或删除自己的菜谱 */
    @PostMapping("/batch")
    public Result<RecipeBatchResultVO> batch(@Validated @RequestBody RecipeBatchRequest request) {
        return Result.ok(recipeService.batch(request));
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        recipeService.delete(id);
        return Result.ok();
    }

    @GetMapping("/{id}")
    public Result<RecipeVO> get(@PathVariable Long id) {
        return Result.ok(recipeService.get(id));
    }

    @GetMapping("/list")
    public Result<List<RecipeVO>> list(@RequestParam(required = false) String category,
                                       @RequestParam(required = false) String keyword) {
        return Result.ok(recipeService.listMine(category, keyword));
    }

    /** 广场：所有人公开的菜谱，按页返回 */
    @GetMapping("/public")
    public Result<List<RecipeVO>> listPublic(@RequestParam(required = false) String category,
                                             @RequestParam(required = false) String keyword,
                                             @RequestParam(required = false) String mealType,
                                             @RequestParam(required = false) String sort,
                                             @RequestParam(required = false) Long authorId,
                                             @RequestParam(defaultValue = "1") Integer page) {
        return Result.ok(recipeService.listPublic(category, keyword, mealType, sort, authorId, page));
    }

    /** 我收藏的菜谱 */
    @GetMapping("/favorites")
    public Result<List<RecipeVO>> favorites() {
        return Result.ok(recipeService.listFavorites());
    }

    @PostMapping("/{id}/favorite")
    public Result<Void> favorite(@PathVariable Long id) {
        recipeService.favorite(id);
        return Result.ok();
    }

    @DeleteMapping("/{id}/favorite")
    public Result<Void> unfavorite(@PathVariable Long id) {
        recipeService.unfavorite(id);
        return Result.ok();
    }

    /** 把别人公开的菜谱复制一份到自己的菜谱里，之后可以自由修改 */
    @PostMapping("/{id}/fork")
    public Result<RecipeVO> fork(@PathVariable Long id) {
        return Result.ok(recipeService.fork(id));
    }

    /** 一键收录某位作者全部公开的菜谱，已经收录过的会跳过 */
    @PostMapping("/fork-all")
    public Result<RecipeForkAllVO> forkAll(@RequestParam Long authorId) {
        return Result.ok(recipeService.forkAll(authorId));
    }

    /** 举报广场上的菜谱 */
    @PostMapping("/{id}/report")
    public Result<Void> report(@PathVariable Long id, @Validated @RequestBody ReportRequest request) {
        recipeService.report(id, request.getReason());
        return Result.ok();
    }

    /** 粘贴文字识别：只返回草稿，不落库 */
    @PostMapping("/recognize/text")
    public Result<RecipeDraft> recognizeText(@Validated @RequestBody RecognizeTextRequest request) {
        return Result.ok(recipeRecognizeService.recognizeText(request.getText()));
    }

    /** 从分享链接导入：只返回草稿（图片已转存），不落库 */
    @PostMapping("/import/link")
    public Result<RecipeImportVO> importLink(@Validated @RequestBody ImportLinkRequest request) {
        return Result.ok(recipeImportService.importFromLink(request.getText()));
    }

    /** 多张截图合并识别成一道菜：只返回草稿，不落库 */
    @PostMapping("/recognize/images")
    public Result<RecipeDraft> recognizeImages(@Validated @RequestBody RecognizeImagesRequest request) {
        return Result.ok(recipeRecognizeService.recognizeImages(request.getImages()));
    }

    /** 拍照/截图识别（单张）：只返回草稿，不落库 */
    @PostMapping("/recognize/image")
    public Result<RecipeDraft> recognizeImage(@RequestParam("file") MultipartFile file) {
        return Result.ok(recipeRecognizeService.recognizeImage(file));
    }
}
