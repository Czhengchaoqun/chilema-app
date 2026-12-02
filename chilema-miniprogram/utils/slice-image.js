// 把用户选的截图转成发给识别接口的内嵌图片。普通截图原样读出；长截图切成几段再读，
// 因为图太长时模型会先整体缩小再看，上面的字就看不清了

// 高是宽的多少倍以上算长截图
const LONG_RATIO = 2.2
// 切出来的每一段，高大约是宽的多少倍（接近一屏）
const PIECE_RATIO = 1.6
// 段数不够分时每一段可以更高一些，但最高不超过宽的这么多倍，再高字就看不清了
const MAX_PIECE_RATIO = 3
// 相邻两段各多带一点对方的内容，避免正好把一行字切成两半
const OVERLAP = 0.04
// 每一段最宽多少像素，手机截图一般就是这个宽度
const MAX_WIDTH = 1080

function imageInfo(path) {
  return new Promise((resolve, reject) => wx.getImageInfo({ src: path, success: resolve, fail: reject }))
}

// 整张读出，不切
function readWhole(path) {
  const ext = (path.split('.').pop() || '').toLowerCase()
  const type = ['png', 'gif', 'webp'].indexOf(ext) >= 0 ? ext : 'jpeg'
  return `data:image/${type};base64,` + wx.getFileSystemManager().readFileSync(path, 'base64')
}

// 算出每张图各切成几段。ratios 是每张图的高宽比，maxPieces 是所有图加起来最多几段。
// 返回每张图的段数；长到在段数限制内切不开时返回 null
function planPieces(ratios, maxPieces) {
  // 1. 理想情况：长截图按接近一屏的高度切，普通截图算一段
  const counts = ratios.map((r) => (r > LONG_RATIO ? Math.ceil(r / PIECE_RATIO) : 1))
  if (counts.reduce((a, b) => a + b, 0) <= maxPieces) return counts
  // 2. 段数超了：普通截图各占一段，剩下的段数按长短分给长截图，每一段会比一屏高
  const longTotal = ratios.reduce((sum, r) => sum + (r > LONG_RATIO ? r : 0), 0)
  const spare = maxPieces - ratios.filter((r) => r <= LONG_RATIO).length
  const squeezed = ratios.map((r) => (r > LONG_RATIO ? Math.max(1, Math.floor(spare * r / longTotal)) : 1))
  // 3. 分完以后每一段还是太高，就没法保证看得清了
  if (ratios.some((r, i) => r / squeezed[i] > MAX_PIECE_RATIO)) return null
  return squeezed
}

// 把一张长截图从上到下切成 count 段，返回各段的内嵌图片
function slice(canvas, path, count) {
  return new Promise((resolve, reject) => {
    const img = canvas.createImage()
    img.onerror = reject
    img.onload = () => {
      try {
        const ctx = canvas.getContext('2d')
        const scale = Math.min(1, MAX_WIDTH / img.width)
        const step = img.height / count
        const extra = step * OVERLAP
        const pieces = []
        for (let i = 0; i < count; i++) {
          const top = Math.max(0, i * step - extra)
          const height = Math.min(img.height, (i + 1) * step + extra) - top
          // 改画布尺寸会同时清空画布，所以每一段都重新设一次
          canvas.width = Math.round(img.width * scale)
          canvas.height = Math.round(height * scale)
          ctx.drawImage(img, 0, top, img.width, height, 0, 0, canvas.width, canvas.height)
          pieces.push(canvas.toDataURL('image/jpeg', 0.85))
        }
        resolve(pieces)
      } catch (e) {
        reject(e)
      }
    }
    img.src = path
  })
}

// paths：用户选的图片；canvas：页面上用来切图的画布；maxPieces：最多切成几段。
// 返回内嵌图片的数组；截图太长切不开时返回 null
function toDataUrls(paths, canvas, maxPieces) {
  return Promise.all(paths.map(imageInfo)).then((infos) => {
    const counts = planPieces(infos.map((info) => info.height / info.width), maxPieces)
    if (!counts) return null
    let chain = Promise.resolve([])
    paths.forEach((path, i) => {
      chain = chain.then((all) => {
        if (counts[i] === 1) return all.concat(readWhole(path))
        // 个别机型上超长的图画不出来，这时退回整张发送，总比识别不了强
        return slice(canvas, path, counts[i]).then((pieces) => all.concat(pieces), () => all.concat(readWhole(path)))
      })
    })
    return chain
  })
}

module.exports = { toDataUrls, planPieces }
