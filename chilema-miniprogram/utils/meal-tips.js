// 点菜汇总里的"搭配和忌口提醒"：根据大家点的菜和各自的口味备注，给主人几句参考。
// 都是按字面做的粗略判断，所以措辞一律是"可能""还没有"，由人来最后确认

// 一些忌口说的是一类东西，菜名和食材里不会直接出现这个词，这里列出它大致对应哪些字眼
const AVOID_WORDS = {
  辣: ['辣', '麻婆', '剁椒', '泡椒'],
  海鲜: ['海鲜', '虾', '蟹', '贝', '蛤', '蚝', '鱿', '海参', '蛏'],
  牛羊肉: ['牛', '羊'],
  内脏: ['肝', '肚', '肠', '腰花', '肫', '血'],
  奶: ['奶', '芝士', '黄油']
}

// 从一句备注里找出忌口的东西。认得"不吃辣""不要香菜""别放葱和蒜""对花生过敏"这几种说法
function extractAvoids(remark) {
  const found = []
  // 前半段匹配"不吃 XX"，XX 一直取到下一个"不/别/忌/免"或标点为止；后半段匹配"XX 过敏"
  const pattern = /(?:不能吃|不吃|不要放|不要|不放|别放|不加|忌口|忌|免)([\u4e00-\u9fa5]+?)(?=不|别|忌|免|过敏|[^\u4e00-\u9fa5]|$)|([\u4e00-\u9fa5]{1,5}?)过敏/g
  let match = pattern.exec(remark || '')
  while (match) {
    const text = match[1] || match[2]
    // "辣和香菜"拆成两样；去掉"对花生"前面的"对"和"辣的"后面的语气字
    text.split(/[和及跟与或]/).forEach((part) => {
      const word = part.replace(/^对/, '').replace(/[的了哦啦呀吧]+$/, '')
      // 太长的多半不是一样食材而是一句话，不拿来匹配
      if (word && word.length <= 4 && found.indexOf(word) < 0) found.push(word)
    })
    match = pattern.exec(remark || '')
  }
  return found
}

// detail 是饭局全貌，orderedDishes 是被点过的菜（带 name、category、ingredientNames）。返回若干句提醒
function buildTips(detail, orderedDishes) {
  const tips = []
  if (!orderedDishes.length) return tips

  // 1. 忌口：谁的备注和哪道已点的菜可能冲突
  detail.members.forEach((member) => {
    const clash = []
    extractAvoids(member.remark).forEach((avoid) => {
      const words = AVOID_WORDS[avoid] || [avoid]
      orderedDishes.forEach((dish) => {
        const text = dish.name + ' ' + (dish.ingredientNames || '')
        if (words.some((w) => text.indexOf(w) >= 0) && clash.indexOf(dish.name) < 0) clash.push(dish.name)
      })
    })
    if (clash.length) tips.push(`${member.nickname}备注"${member.remark}"，${clash.join('、')}可能不合适`)
  })

  // 2. 搭配和菜量只在还能改的时候提醒，结束或解散后说了也没用；一个人点菜也不用提醒
  const people = detail.members.length
  if (detail.status !== 'OPEN' || people < 2) return tips
  const ordered = {}
  orderedDishes.forEach((d) => { ordered[d.category] = true })
  const onMenu = {}
  detail.menu.forEach((d) => { onMenu[d.category] = true })
  // 2.1 只提醒菜单里有、但还没人点的类别，菜单里本来就没有的不提
  if (ordered['荤菜'] && !ordered['素菜'] && !ordered['凉菜'] && (onMenu['素菜'] || onMenu['凉菜'])) {
    tips.push('点的都是荤菜，菜单里还有素菜可以配')
  }
  if (people >= 3 && !ordered['汤羹'] && onMenu['汤羹']) tips.push('还没有人点汤')
  // 2.2 菜量：家常请客一般按"人数 + 1"道菜准备
  const count = orderedDishes.length
  if (count < people) tips.push(`${people} 个人点了 ${count} 道菜，可能不太够，一般按人数加一道来准备`)
  if (count > people * 2 + 1) tips.push(`${people} 个人点了 ${count} 道菜，可能吃不完`)
  return tips
}

module.exports = { extractAvoids, buildTips }
