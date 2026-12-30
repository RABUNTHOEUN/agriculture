#!/usr/bin/env node
// Simulates a field device against the device API, so IoT features can be tried without hardware.
//
//   node tools/iot-simulator.mjs --key agc_dev_... [--url http://localhost:8080/api/v1] [--interval 15]
//                                [--moisture 40] [--dry-rate 1.5] [--once]
//
// Every interval it sends soil_moisture, temperature, humidity, light, battery and RSSI, then
// polls for commands. Soil moisture drifts down; IRRIGATE / PUMP_ON / VALVE_OPEN raise it and
// report waterUsed + moistureBefore/After, which the API logs as an Irrigation record.
// Needs Node 18+ (global fetch). Env vars DEVICE_KEY and API_URL work too.

const args = Object.fromEntries(
  process.argv.slice(2).reduce((pairs, arg, i, all) => {
    if (arg.startsWith("--")) pairs.push([arg.slice(2), all[i + 1]?.startsWith("--") || all[i + 1] === undefined ? "true" : all[i + 1]])
    return pairs
  }, [])
)

const key = args.key ?? process.env.DEVICE_KEY
const url = (args.url ?? process.env.API_URL ?? "http://localhost:8080/api/v1").replace(/\/+$/, "")
const interval = Number(args.interval ?? 15) * 1000
const dryRate = Number(args["dry-rate"] ?? 1.5)
const once = args.once === "true"
if (!key) {
  console.error("Missing --key (or DEVICE_KEY). Create a device in the dashboard to get one.")
  process.exit(1)
}

let moisture = Number(args.moisture ?? 40)
let battery = 100
let tick = 0

const round = (n, d = 1) => Math.round(n * 10 ** d) / 10 ** d
const jitter = (spread) => (Math.random() - 0.5) * 2 * spread

async function call(method, path, body) {
  const res = await fetch(`${url}${path}`, {
    method,
    headers: { "X-Device-Key": key, ...(body ? { "Content-Type": "application/json" } : {}) },
    body: body ? JSON.stringify(body) : undefined,
  })
  const text = await res.text()
  const json = text ? JSON.parse(text) : null
  if (!res.ok) throw new Error(`${method} ${path} → ${res.status} ${json?.message ?? text}`)
  return json?.data ?? json
}

async function sendReadings() {
  const hour = new Date().getHours() + new Date().getMinutes() / 60
  const daylight = Math.max(0, Math.sin(((hour - 6) / 12) * Math.PI))
  moisture = Math.max(5, moisture - dryRate * (0.5 + daylight) + jitter(0.3))
  battery = Math.max(5, battery - 0.05)
  const readings = [
    { metric: "soil_moisture", value: round(moisture), unit: "%" },
    { metric: "temperature", value: round(22 + 10 * daylight + jitter(0.8)), unit: "°C" },
    { metric: "humidity", value: round(75 - 25 * daylight + jitter(2)), unit: "%" },
    { metric: "light", value: Math.round(60000 * daylight + jitter(200) + 200), unit: "lux" },
  ]
  const result = await call("POST", "/device/readings", { readings, battery: round(battery), rssi: Math.round(-65 + jitter(8)), firmware: "sim-1.0.0" })
  console.log(
    `[${new Date().toLocaleTimeString()}] sent ${result.accepted} readings (moisture ${round(moisture)}%)` +
      (result.alertsOpened ? `, ${result.alertsOpened} alert(s) opened` : "") +
      (result.commandsQueued ? `, ${result.commandsQueued} automation command(s) queued` : "")
  )
}

async function runCommands() {
  const commands = await call("GET", "/device/commands")
  for (const command of commands) {
    console.log(`  ▶ command #${command.commandId} ${command.action} ${JSON.stringify(command.payload ?? {})}`)
    let result
    if (["IRRIGATE", "PUMP_ON", "VALVE_OPEN"].includes(command.action)) {
      const minutes = Number(command.payload?.durationMinutes ?? 15)
      const before = round(moisture)
      moisture = Math.min(95, moisture + minutes * 1.2)
      result = {
        status: "SUCCEEDED",
        message: `Irrigated ${minutes} min`,
        data: { waterUsed: Math.round(minutes * 21), moistureBefore: before, moistureAfter: round(moisture) },
      }
    } else if (["PUMP_OFF", "VALVE_CLOSE", "FAN_ON", "FAN_OFF"].includes(command.action)) {
      result = { status: "SUCCEEDED", message: `${command.action} done` }
    } else {
      result = { status: "FAILED", message: `Unsupported action ${command.action}` }
    }
    await call("POST", `/device/commands/${command.commandId}/result`, result)
    console.log(`  ✓ reported ${result.status}: ${result.message}`)
  }
}

async function loop() {
  tick++
  try {
    await sendReadings()
    await runCommands()
  } catch (e) {
    console.error(`  ✗ ${e.message}`)
    if (/→ 401/.test(e.message)) process.exit(1)
  }
  if (!once) setTimeout(loop, interval)
}

console.log(`Simulating device at ${url} every ${interval / 1000}s (Ctrl+C to stop)`)
loop()
