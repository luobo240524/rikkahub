// 一次性的取证脚本：在 asar 字节流里搜关键 token，打印上下文片段。
// 用于确认 DSH 的 home 目录解析是否支持 DSH_HOME 环境变量覆盖。
const fs = require('fs')

const file = process.argv[2]
const tokens = process.argv.slice(3)
const buf = fs.readFileSync(file)
const text = buf.toString('latin1') // 字节级一一对应，避免 utf8 断字

for (const token of tokens) {
  let idx = -1
  let count = 0
  while ((idx = text.indexOf(token, idx + 1)) !== -1 && count < 6) {
    count++
    const start = Math.max(0, idx - 220)
    const end = Math.min(text.length, idx + 260)
    const snippet = text.slice(start, end).replace(/[^\x20-\x7e\n]/g, '.')
    console.log(`\n=== ${token} @${idx} ===`)
    console.log(snippet)
  }
  if (count === 0) console.log(`\n=== ${token}: not found ===`)
}
