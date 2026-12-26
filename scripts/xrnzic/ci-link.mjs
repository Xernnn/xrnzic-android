#!/usr/bin/env node
// Stands in for the laptop on a sync server of its own (ws://127.0.0.1:8080): links, gives the phone
// the made-up picks and mixes of docs/xrnzic/sync-sample.json, and checks what the phone says back.
// Writes the pairing code to <dir>/link-code, everything the phone sent to <dir>/link.jsonl and each
// step that worked to <dir>/link.txt. Ends with 0 after the last one, with 1 after five minutes.
import { appendFileSync, readFileSync, writeFileSync } from 'node:fs'
import { isDeepStrictEqual } from 'node:util'

const dir = process.argv[2]
const sample = JSON.parse(readFileSync(new URL('../../docs/xrnzic/sync-sample.json', import.meta.url)))
const now = Date.now()
const mine = structuredClone(sample.message)
mine.taste.at_ms = now
mine.hiding.at_ms = now
// The emulator is signed out, and so is this laptop.
Object.assign(mine.mixes, { made_ms: now, day: new Date(now).toISOString().slice(0, 10), account: '' })

const socket = new WebSocket('ws://127.0.0.1:8080/ws')
const say = message => socket.send(JSON.stringify(message))
const to = (id, action) => say({ type: 'remote', to: id, action })
const hello = reply => ({ kind: 'sync_hello', v: 1, reply, history: true, searches: true, theme: false, plays_since: 0 })
const done = step => { console.log(step); appendFileSync(`${dir}/link.txt`, step + '\n') }

const same = (a, b) => isDeepStrictEqual(a, b)
const steps = [
  ['the phone sends its own after the hello', m => m.v === 1 && m.taste && m.hiding && m.skips, id => to(id, mine)],
  ['the picks and hiding given to it are taken, and the mixes are not sent back',
    m => same(m.taste, mine.taste) && same(m.hiding, mine.hiding) && m.skips.dddddddddd4 === 2 && !m.mixes,
    id => to(id, hello(false))],
  ['the mixes given to it are the ones it has', m => same(m.mixes, mine.mixes), () => {}],
  ['hiding switched on the phone arrives', m => m.hiding.at_ms > now && m.hiding.automatic === !mine.hiding.automatic && !m.mixes, () => process.exit(0)],
]

socket.onopen = () => {
  say({ type: 'join_link', secret: 'made-up-secret-for-the-build-only-0123456789abc', device_id: 'laptop', name: 'laptop' })
  say({ type: 'pair_start' })
  setInterval(() => say({ type: 'ping' }), 10_000)
}
socket.onmessage = ({ data }) => {
  const message = JSON.parse(data)
  if (message.type === 'pair_code') writeFileSync(`${dir}/link-code`, message.code)
  if (message.type === 'error') console.log(data)
  // The one that was here first says hello, as laptop xrnzic does.
  if (message.type === 'user_joined') to(message.user.user_id, hello(true))
  if (message.type === 'user_reconnected') to(message.user_id, hello(true))
  if (message.type !== 'remote') return
  const { from, action } = message
  appendFileSync(`${dir}/link.jsonl`, JSON.stringify(action) + '\n')
  if (action.kind === 'sync_hello' && action.reply) to(from, hello(false))
  if (action.kind !== 'sync_xrnzic') return
  const [name, right, then] = steps[0]
  if (!right(action)) return
  done(name)
  steps.shift()
  then(from)
}
socket.onclose = () => { console.log('the server closed the connection'); process.exit(1) }
setTimeout(() => { console.log(`never came: ${steps[0][0]}`); process.exit(1) }, 300_000)
