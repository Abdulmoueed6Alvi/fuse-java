// Makes random scenarios and runs them in Fuse.js 7.5.0, so the Java tests
// can run the same scenarios and compare. Used by CompatTest.java.
//   node compat.mjs <first seed> <count>   one JSON line per seed: {seed, scenario, expected}
//   node compat.mjs show <seed>            one scenario and its result, readable
//   node compat.mjs pow <count>            random [x, y, Math.pow(x, y)] triples
import Fuse from 'fuse.js'

function rng(seed) {
  let s = (seed * 2654435761) >>> 0
  return () => {
    s = (s + 0x6D2B79F5) >>> 0
    let t = s
    t = Math.imul(t ^ (t >>> 15), t | 1)
    t ^= t + Math.imul(t ^ (t >>> 7), t | 61)
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296
  }
}

const WORDS = [
  'old', 'man', 'war', 'lock', 'artist', 'html5', 'javascript', 'java', 'search', 'fuzzy', 'engine', 'apple',
  'banana', 'orange', 'the', 'of', 'and', 'a', 'guide', 'to', 'programming', 'patterns', 'design', 'scalzi',
  'café', 'crème', 'brûlée', 'naïve', 'résumé', 'straße', 'Ærø', 'łódź', 'Đà', 'Nẵng', 'Ελληνικά', 'ΣΟΦΟΣ',
  'ΟΔΟΣ', 'İstanbul', 'IŞIK', '東京', 'タワー', '한국어', 'اردو', 'مُحَمَّد', 'שָׁלוֹם', 'हिन्दी', 'über', 'Ångström',
  'e\u0301te\u0301', '2024', 'v1.2', 'C++', '#tag', 'e-mail', 'co-op', '😀smile', '𝒜lpha', 'ǅemal', 'ﬁne',
  'Ⅻ', 'x²', 'ħot', 'Øre', 'ßig', 'ŧest', 'ıi', 'NEW', 'York', 'new-york', 'the_end', 'a|b', '"quoted"', "it's",
  '^caret', 'end$', '=eq', '!bang', "'tick", '\u{105C9}\u{105E4}', '\u{11383}\u{11391}', 'ǆ', 'Ḁx'
]
const SEPS = [' ', ' ', ' ', ' ', '  ', '\t', '\u00a0', '\n', ', ', ' - ', '\u3000']

function pick(r, list) { return list[Math.floor(r() * list.length)] }
function int(r, lo, hi) { return lo + Math.floor(r() * (hi - lo + 1)) }

function phrase(r, lo, hi) {
  const n = int(r, lo, hi)
  let out = ''
  for (let i = 0; i < n; i++) {
    let w = pick(r, WORDS)
    if (r() < 0.15) w = w.toUpperCase()
    else if (r() < 0.15) w = w.charAt(0).toUpperCase() + w.slice(1)
    out += (i ? pick(r, SEPS) : '') + w
  }
  return out
}

function typo(r, word) {
  const chars = [...word]
  if (chars.length < 2) return word
  const i = int(r, 0, chars.length - 1)
  switch (int(r, 0, 4)) {
    case 0: chars.splice(i, 1); break
    case 1: chars.splice(i, 0, pick(r, ['x', 'e', 'a', 'é', ' '])); break
    case 2: chars[i] = pick(r, ['q', 'o', 'ö', 'I']); break
    case 3: if (i + 1 < chars.length) { const t = chars[i]; chars[i] = chars[i + 1]; chars[i + 1] = t } break
    default: return word.toLowerCase()
  }
  return chars.join('')
}

function maybeText(r) {
  const x = r()
  if (x < 0.04) return ''
  if (x < 0.07) return '   '
  if (x < 0.09) return null
  return phrase(r, 1, 7)
}

function makeDoc(r) {
  const d = {}
  if (r() < 0.95) d.title = maybeText(r)
  if (r() < 0.8) d.author = r() < 0.1 ? null : (r() < 0.15 ? [{ name: phrase(r, 1, 2) }, { name: phrase(r, 1, 2) }, null] : { name: maybeText(r), country: pick(r, ['UK', 'US', 'Pakistan', 'Türkiye']) })
  if (r() < 0.7) {
    const tags = []
    const n = int(r, 0, 5)
    for (let i = 0; i < n; i++) {
      const x = r()
      tags.push(x < 0.08 ? null : x < 0.15 ? int(r, 0, 99) : x < 0.18 ? [pick(r, WORDS), pick(r, WORDS)] : x < 0.2 ? true : x < 0.23 ? '  ' : pick(r, WORDS))
    }
    d.tags = tags
  }
  if (r() < 0.6) d.year = r() < 0.1 ? 1.5 + int(r, 0, 9) : int(r, 1900, 2025)
  if (r() < 0.3) d.available = r() < 0.5
  if (r() < 0.5) d.description = phrase(r, 3, 30)
  if (r() < 0.3) d.chapters = Array.from({ length: int(r, 0, 3) }, () => (r() < 0.1 ? null : { title: maybeText(r), pages: int(r, 1, 400) }))
  if (r() < 0.2) d['a.b'] = phrase(r, 1, 2)
  return d
}

const KEY_POOL = ['title', 'author.name', 'tags', 'description', 'year', 'available', 'chapters.title', 'chapters.pages',
  ['a.b'], ['author', 'name'], 'missing', 'title.length', 'author', 'a..b', 'chapters']

function makeKeys(r) {
  const n = int(r, 1, 4)
  const keys = []
  for (let i = 0; i < n; i++) {
    const name = pick(r, KEY_POOL)
    const x = r()
    if (x < 0.5) keys.push(name)
    else if (x < 0.97) keys.push({ name, weight: pick(r, [1, 2, 0.5, 3, 0.1, 10]) })
    else if (x < 0.985) keys.push({ name, weight: pick(r, [0, -1]) })
    else keys.push({ weight: 2 })
  }
  return keys
}

function makeOptions(r, objects) {
  const o = {}
  if (objects) o.keys = makeKeys(r)
  if (r() < 0.2) o.isCaseSensitive = true
  if (r() < 0.3) o.ignoreDiacritics = true
  o.includeScore = r() < 0.9
  if (r() < 0.5) o.includeMatches = true
  if (r() < 0.2) o.findAllMatches = true
  if (r() < 0.3) o.minMatchCharLength = pick(r, [1, 2, 3, 5])
  if (r() < 0.3) o.location = pick(r, [0, 2, 10, 40])
  if (r() < 0.6) o.threshold = pick(r, [0, 0.2, 0.4, 0.6, 0.8, 1, 0.35])
  if (r() < 0.3) o.distance = pick(r, [0, 10, 1000, 3.5, 100])
  if (r() < 0.25) o.useExtendedSearch = true
  if (r() < 0.25) o.useTokenSearch = true
  if (o.useTokenSearch && r() < 0.5) o.tokenMatch = 'all'
  if (r() < 0.25) o.ignoreLocation = true
  if (r() < 0.15) o.ignoreFieldNorm = true
  if (r() < 0.25) o.fieldNormWeight = pick(r, [0, 0.5, 2, 1])
  if (r() < 0.15) o.shouldSort = false
  return o
}

const EXT = ['=', "'", '^', '!', '!^', '']
function extendedQuery(r) {
  const parts = []
  const n = int(r, 1, 4)
  for (let i = 0; i < n; i++) {
    let w = r() < 0.2 ? phrase(r, 2, 2) : r() < 0.05 ? '' : pick(r, WORDS)
    const op = pick(r, EXT)
    const quoted = r() < 0.25
    const suffix = r() < 0.15
    w = quoted ? '"' + w + '"' : w.replace(/ /g, '')
    parts.push(r() < 0.03 ? pick(r, ['=""', '""', "'\"\"", '!""$', '$', '"a b', '="x"y"']) : op + w + (suffix ? '$' : ''))
    if (r() < 0.15) parts.push(pick(r, ['|', '\\|', '| ', '']))
  }
  return parts.join(' ')
}

function textQuery(r, docTexts) {
  const x = r()
  if (x < 0.04) return ''
  if (x < 0.07) return pick(r, ['   ', '\t', '\u00a0', '\n '])
  if (x < 0.15 && docTexts.length) {
    const t = pick(r, docTexts)
    const start = int(r, 0, Math.max(0, t.length - 1))
    return t.slice(start, start + int(r, 2, 60))
  }
  if (x < 0.22) return phrase(r, 6, 14)
  let q = phrase(r, 1, 3)
  if (r() < 0.6) q = q.split(' ').map((w) => (r() < 0.5 ? typo(r, w) : w)).join(' ')
  return q
}

function logicalQuery(r, keys, depth) {
  const keyIds = keys.map((k) => (typeof k === 'object' && !Array.isArray(k) ? k.name : k)).filter((k) => k !== undefined)
  const leaf = () => {
    const x = r()
    const key = keyIds.length && r() < 0.9 ? pick(r, keyIds) : 'other'
    const id = Array.isArray(key) ? key.join('.') : key
    const pattern = pick(r, WORDS).toLowerCase()
    if (x < 0.15) return { $path: Array.isArray(key) ? key : String(key).split('.'), $val: typo(r, pattern) }
    if (x < 0.25) return typo(r, pattern)
    if (x < 0.32) return { [id]: pattern, title: typo(r, pick(r, WORDS)) }
    if (x < 0.34) return { [id]: 7 }
    return { [id]: r() < 0.5 ? typo(r, pattern) : pattern }
  }
  if (depth <= 0 || r() < 0.35) return leaf()
  const n = int(r, 1, 3)
  const children = Array.from({ length: n }, () => logicalQuery(r, keys, depth - 1))
  const x = r()
  if (x < 0.45) return { $and: children }
  if (x < 0.9) return { $or: children }
  return { $and: children.slice(0, 1), $or: children.slice(1) }
}

export function makeScenario(seed) {
  const r = rng(seed)
  const objects = r() < 0.7
  const n = int(r, 0, 40)
  const docs = []
  for (let i = 0; i < n; i++) docs.push(objects ? makeDoc(r) : (r() < 0.05 ? null : r() < 0.05 ? '  ' : phrase(r, 1, 9)))
  const options = makeOptions(r, objects)
  const texts = objects ? docs.map((d) => (d && typeof d.title === 'string' ? d.title : '')).filter(Boolean) : docs.filter((d) => typeof d === 'string')
  const steps = []
  const count = int(r, 4, 12)
  for (let i = 0; i < count; i++) {
    const x = r()
    const limit = r() < 0.25 ? pick(r, [0, 1, 3, 10, -1]) : undefined
    if (x < 0.06) steps.push({ op: 'add', doc: objects ? makeDoc(r) : phrase(r, 1, 6) })
    else if (x < 0.09) steps.push({ op: 'removeAt', index: int(r, -1, docs.length + 1) })
    else if (x < 0.12) steps.push({ op: 'remove', indices: [int(r, 0, 9), int(r, 0, 30), int(r, 0, 3)] })
    else if (objects && x < 0.22) steps.push({ op: 'search', query: logicalQuery(r, options.keys || [], 2), limit })
    else if (options.useExtendedSearch && x < 0.6) steps.push({ op: 'search', query: extendedQuery(r), limit })
    else steps.push({ op: 'search', query: textQuery(r, texts), limit })
  }
  const matches = []
  for (let i = 0; i < 3; i++) {
    const mo = makeOptions(r, false)
    if (r() < 0.8) delete mo.useTokenSearch
    matches.push({ pattern: r() < 0.3 ? extendedQuery(r) : textQuery(r, texts), text: pick(r, texts.length ? texts : ['x']) || phrase(r, 1, 5), options: mo })
  }
  return { docs, options, parsedIndex: r() < 0.2, steps, matches }
}

function errorText(e) {
  return e instanceof TypeError ? 'TypeError' : String(e && e.message)
}

export function run(s) {
  const out = {}
  try {
    let index
    if (s.parsedIndex) {
      const made = Fuse.createIndex(s.options.keys || [], s.docs, { fieldNormWeight: s.options.fieldNormWeight })
      index = Fuse.parseIndex(JSON.parse(JSON.stringify(made)), { fieldNormWeight: s.options.fieldNormWeight })
    }
    const fuse = new Fuse(s.docs, s.options, index)
    out.steps = s.steps.map((step) => {
      try {
        if (step.op === 'add') { fuse.add(step.doc); return null }
        if (step.op === 'removeAt') { fuse.removeAt(step.index); return null }
        if (step.op === 'remove') return fuse.remove((doc, i) => step.indices.includes(i)).length
        const results = fuse.search(step.query, step.limit === undefined ? undefined : { limit: step.limit })
        return results.map((res) => ({ refIndex: res.refIndex, matches: res.matches, score: res.score }))
      } catch (e) {
        return { error: errorText(e) }
      }
    })
    out.index = JSON.stringify(fuse.getIndex())
  } catch (e) {
    out.error = errorText(e)
  }
  out.matches = s.matches.map((m) => {
    try {
      return Fuse.match(m.pattern, m.text, m.options)
    } catch (e) {
      return { error: errorText(e) }
    }
  })
  return out
}

function readStdin() {
  return new Promise((resolve) => {
    let data = ''
    process.stdin.setEncoding('utf8')
    process.stdin.on('data', (c) => { data += c })
    process.stdin.on('end', () => resolve(data))
  })
}

const [mode, a, b] = process.argv.slice(2)
if (mode === 'show') {
  const s = makeScenario(Number(a))
  console.log(JSON.stringify(s, null, 1))
  console.log(JSON.stringify(run(JSON.parse(JSON.stringify(s))), null, 1))
} else if (mode === 'pow') {
  const r = rng(99)
  const lines = []
  const special = [0, -0, 1, -1, 2, 0.5, -0.5, 3, Infinity, -Infinity, NaN, 1e-310, 1e308, Number.EPSILON, 1 / 3, 1e15]
  for (const x of special) for (const y of special) lines.push([x, y])
  for (let i = 0; i < Number(a); i++) {
    const x = pick(r, [r(), r() * 10, r() * 1e6, -r() * 5, Number.EPSILON * r() * 100, 1 + r() * 1e-9, r() * 1e-300])
    const y = pick(r, [r() * 3, -r() * 3, Math.floor(r() * 20) - 10, r() * 700, Math.round(1000 / Math.sqrt(1 + int(r, 0, 50))) / 1000 * pick(r, [0.5, 1, 2, 3])])
    lines.push([x, y])
  }
  const str = (v) => (Object.is(v, -0) ? '-0' : String(v))
  process.stdout.write(lines.map(([x, y]) => [x, y, Math.pow(x, y)].map(str).join(' ')).join('\n') + '\n')
} else if (mode !== undefined && !Number.isNaN(Number(mode))) {
  const first = Number(mode)
  const count = Number(a || 1)
  const lines = []
  for (let seed = first; seed < first + count; seed++) {
    const scenario = makeScenario(seed)
    const copy = JSON.parse(JSON.stringify(scenario))
    lines.push(JSON.stringify({ seed, scenario: JSON.parse(JSON.stringify(scenario)), expected: JSON.stringify(run(copy)) }))
  }
  process.stdout.write(lines.join('\n') + '\n')
} else if (mode === 'run') {
  const input = JSON.parse(await readStdin())
  process.stdout.write(JSON.stringify(input.map((s) => run(s))))
}
