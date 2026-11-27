// 没有封面图的菜用"菜名首字 + 底色"占位。底色按菜名固定挑选，同一道菜在各个页面颜色一致，列表也不会一片同色
const COVER_COLORS = [
  { bg: '#FFF0E8', fg: '#F26B3A' },
  { bg: '#FFF6DB', fg: '#C98A00' },
  { bg: '#E8F5EC', fg: '#2E8B57' },
  { bg: '#E9F1FB', fg: '#3D6FB0' },
  { bg: '#F6EAF7', fg: '#9A4FA6' },
  { bg: '#FDECEC', fg: '#D64545' }
]

function coverStyle(name) {
  let sum = 0
  for (let i = 0; i < name.length; i++) sum += name.charCodeAt(i)
  const color = COVER_COLORS[sum % COVER_COLORS.length]
  return `background:${color.bg};color:${color.fg};`
}

// 列表里用缩略图：后端约定把图片地址里的 /files/ 换成 /files/thumb/ 就是缩略图，
// 列表不再下载整张原图，加载更快也更省流量。不是本服务上传的图片原样返回
function thumbUrl(url) {
  if (!url || url.indexOf('/files/') < 0 || url.indexOf('/files/thumb/') >= 0) return url || ''
  return url.replace('/files/', '/files/thumb/')
}

// 给菜谱补上列表展示要用的字段：首字、占位配色、缩略图、"N 种食材 · M 步"的摘要
function decorateRecipe(recipe) {
  const parts = []
  if (recipe.ingredientCount) parts.push(`${recipe.ingredientCount} 种食材`)
  if (recipe.stepCount) parts.push(`${recipe.stepCount} 步`)
  return {
    ...recipe,
    initial: recipe.name.slice(0, 1),
    coverStyle: coverStyle(recipe.name),
    coverThumb: thumbUrl(recipe.coverUrl),
    summary: parts.join(' · ')
  }
}

module.exports = { coverStyle, thumbUrl, decorateRecipe }
