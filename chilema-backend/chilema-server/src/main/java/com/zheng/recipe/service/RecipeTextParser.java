package com.zheng.recipe.service;

import com.zheng.recipe.dto.IngredientDTO;
import com.zheng.recipe.dto.RecipeDraft;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * @className RecipeTextParser
 * @description 不依赖大模型，按常见写法把一段菜谱文字拆成菜名、食材、步骤和备注。拆得不准的地方由用户在录入页修改
 * @author zhengchaoqun
 * @date 2026/11/30 15:44
 */
@Component
public class RecipeTextParser {

    private static final int MAX_NAME = 30;
    private static final int MAX_ITEM = 20;
    private static final int MAX_STEP = 300;
    private static final int MAX_REMARK = 500;
    private static final int MAX_ROWS = 50;

    /** 一行开头是"食材：""用料：""调料："这类小标题。前面允许有表情符号等非文字字符 */
    private static final Pattern INGREDIENT_HEAD = Pattern.compile(
            "^[^\\u4e00-\\u9fa5A-Za-z0-9]*(?:食材|用料|材料|原料|配料|主料|辅料|调料|酱汁|料汁|准备)[^：:]{0,6}[：:]\\s*(.*)$");

    /** 一行开头是"步骤：""做法："这类小标题 */
    private static final Pattern STEP_HEAD = Pattern.compile(
            "^[^\\u4e00-\\u9fa5A-Za-z0-9]*(?:步骤|做法|制作方法|制作过程|方法|教程|过程)[^：:]{0,6}[：:]\\s*(.*)$");

    /** 一行开头是"小贴士：""Tips："这类小标题 */
    private static final Pattern TIP_HEAD = Pattern.compile(
            "^[^\\u4e00-\\u9fa5A-Za-z0-9]*(?:小贴士|贴士|小技巧|小tips|tips|Tips|TIPS|注意事项|注意)[^：:]{0,4}[：:]\\s*(.*)$");

    /** 一行开头的步骤序号："1.""2、""（3）""第四步""①""Step 5" */
    private static final Pattern STEP_NUMBER = Pattern.compile(
            "^(?:第[一二三四五六七八九十\\d]+步[：:、.]?|[（(]?\\d{1,2}[）)][、.．:：]?|\\d{1,2}[、.．:：]|[①-⑳]|(?i:step)\\s*\\d{1,2}[：:、.]?)\\s*(.*)$");

    /** 食材后面跟着的用量："2个""半颗""一小勺""适量" */
    private static final Pattern AMOUNT = Pattern.compile(
            "^(.+?)[\\s：:]*((?:\\d|半|适量|少许|若干|[一二两三四五六七八九十几]+(?:小|大|汤|茶)?[个勺根块片把碗杯斤两克颗瓣只条粒滴段盒袋包]).*)$");

    /**
     * @param title 标题，没有时传 null，会用正文第一行当菜名
     * @param text  正文
     */
    public RecipeDraft parse(String title, String text) {
        // 1. 清理：去掉表情代码、话题标签、@某人和数据库存不了的表情符号
        List<String> lines = new ArrayList<>();
        for (String line : clean(text).split("\\n")) {
            if (StringUtils.hasText(line)) {
                lines.add(line.trim());
            }
        }

        // 2. 逐行归类：遇到小标题就切换到对应的段落，小标题之前的内容算简介
        List<String> intro = new ArrayList<>();
        List<String> ingredientLines = new ArrayList<>();
        List<String> stepLines = new ArrayList<>();
        List<String> tipLines = new ArrayList<>();
        List<String> current = intro;
        for (String line : lines) {
            Matcher matcher;
            if ((matcher = INGREDIENT_HEAD.matcher(line)).matches()) {
                current = ingredientLines;
                line = matcher.group(1);
            } else if ((matcher = STEP_HEAD.matcher(line)).matches()) {
                current = stepLines;
                line = matcher.group(1);
            } else if ((matcher = TIP_HEAD.matcher(line)).matches()) {
                current = tipLines;
                line = matcher.group(1);
            }
            if (StringUtils.hasText(line)) {
                current.add(line.trim());
            }
        }
        // 2.1 没写"步骤："小标题、但正文里有带序号的行时，把从第一个序号开始的内容当作步骤
        if (stepLines.isEmpty()) {
            List<String> source = ingredientLines.isEmpty() ? intro : ingredientLines;
            for (int i = 0; i < source.size(); i++) {
                if (STEP_NUMBER.matcher(source.get(i)).matches()) {
                    stepLines.addAll(source.subList(i, source.size()));
                    source.subList(i, source.size()).clear();
                    break;
                }
            }
        }

        // 3. 食材：按逗号、顿号、换行拆开（括号里的不拆），再把名称和用量分开
        List<IngredientDTO> ingredients = new ArrayList<>();
        for (String line : ingredientLines) {
            for (String item : splitOutsideBrackets(line)) {
                if (ingredients.size() >= MAX_ROWS) {
                    break;
                }
                IngredientDTO ingredient = new IngredientDTO();
                Matcher matcher = AMOUNT.matcher(item);
                if (matcher.matches()) {
                    ingredient.setName(limit(matcher.group(1).trim(), MAX_ITEM));
                    ingredient.setAmount(limit(matcher.group(2).trim(), MAX_ITEM));
                } else {
                    ingredient.setName(limit(item, MAX_ITEM));
                    ingredient.setAmount("");
                }
                ingredients.add(ingredient);
            }
        }

        // 4. 步骤：带序号的行开始新的一步，不带序号的行接在上一步后面；全都没有序号时每行算一步
        boolean numbered = stepLines.stream().anyMatch(l -> STEP_NUMBER.matcher(l).matches());
        List<String> steps = new ArrayList<>();
        for (String line : stepLines) {
            Matcher matcher = STEP_NUMBER.matcher(line);
            if (matcher.matches()) {
                steps.add(matcher.group(1).trim());
            } else if (numbered && !steps.isEmpty()) {
                steps.set(steps.size() - 1, steps.get(steps.size() - 1) + "\n" + line);
            } else {
                steps.add(line);
            }
        }
        List<String> limitedSteps = new ArrayList<>();
        for (String step : steps) {
            if (StringUtils.hasText(step) && limitedSteps.size() < MAX_ROWS) {
                limitedSteps.add(limit(step, MAX_STEP));
            }
        }

        // 5. 菜名：优先用标题，没有就用正文第一行
        String name = StringUtils.hasText(title) ? clean(title).trim() : (lines.isEmpty() ? "" : lines.get(0));
        // 6. 备注：小贴士优先；食材和步骤都没拆出来时，把正文原样放进备注，至少内容不丢
        String remark = String.join("\n", tipLines);
        if (ingredients.isEmpty() && limitedSteps.isEmpty()) {
            remark = String.join("\n", intro);
        }

        RecipeDraft draft = new RecipeDraft();
        draft.setName(limit(name, MAX_NAME));
        draft.setCategory(guessCategory(name));
        draft.setIngredients(ingredients);
        draft.setSteps(limitedSteps);
        draft.setRemark(limit(remark, MAX_REMARK));
        return draft;
    }

    private String clean(String text) {
        return (text == null ? "" : text)
                .replace("\r", "")
                // 小红书的表情代码，例如 [暗中观察R]
                .replaceAll("\\[[^\\[\\]\\n]{1,8}R\\]", "")
                // 话题标签，例如 #家常菜[话题]#
                .replaceAll("#[^#\\n]{1,30}\\[话题\\]#", "")
                .replaceAll("@\\S+", "")
                // 表情符号是 4 字节字符，有的库表存不了，统一去掉。要按"整个字符"匹配；
                // 按前后两半分别匹配的话 Java 的正则不认，截断长度时还会把它切成两半
                .replaceAll("[\\x{10000}-\\x{10FFFF}]", "")
                .replace("\t", " ");
    }

    /** 按逗号、顿号、分号拆分，括号里的内容不拆；没有标点、只用空格隔开的一串名称也拆开 */
    private List<String> splitOutsideBrackets(String line) {
        List<String> parts = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        int depth = 0;
        for (char c : line.toCharArray()) {
            if (c == '（' || c == '(') {
                depth++;
            } else if (c == '）' || c == ')') {
                depth = Math.max(0, depth - 1);
            }
            if (depth == 0 && (c == '，' || c == ',' || c == '、' || c == '；' || c == ';')) {
                parts.add(current.toString());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        parts.add(current.toString());

        List<String> result = new ArrayList<>();
        for (String part : parts) {
            String item = part.trim().replaceAll("[。.]+$", "");
            if (!StringUtils.hasText(item)) {
                continue;
            }
            // "杏鲍菇 干辣椒 蒜末"这种只用空格隔开、又不带用量的，按空格拆
            if (parts.size() == 1 && item.contains(" ") && !item.matches(".*\\d.*") && !item.contains("（") && !item.contains("(")) {
                for (String word : item.split("\\s+")) {
                    result.add(word);
                }
            } else {
                result.add(item);
            }
        }
        return result;
    }

    /** 按菜名里的字眼猜一个分类，猜不出来返回空串，由用户自己选 */
    private String guessCategory(String title) {
        // 标题里常见的"超下饭""下饭神器"说的是配饭吃，不是这道菜本身是饭，先去掉再判断
        String name = title.replace("下饭", "").replace("下酒", "");
        if (name.matches(".*(汤|羹|煲).*")) {
            return "汤羹";
        }
        if (name.matches(".*(蛋糕|布丁|甜品|奶冻|慕斯|饼干|糖水|双皮奶|蛋挞).*")) {
            return "甜品";
        }
        if (name.matches(".*(奶茶|果汁|饮|咖啡|柠檬茶|气泡水).*")) {
            return "饮品";
        }
        if (name.matches(".*(凉拌|拍黄瓜|凉菜|冷盘).*")) {
            return "凉菜";
        }
        if (name.matches(".*(饭|面|粥|饼|饺|包子|馒头|馄饨|粉|年糕|吐司|三明治).*")) {
            return "主食";
        }
        if (name.matches(".*(肉|鸡|鸭|鹅|鱼|虾|蟹|排骨|牛|羊|猪|肥肠|培根|火腿|翅|腿).*")) {
            return "荤菜";
        }
        return "";
    }

    private String limit(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max);
    }
}
