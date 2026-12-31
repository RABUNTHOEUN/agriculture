# Connecting an ESP32 to AGC Farm

This guide takes an ESP32 from the box to sending soil moisture, temperature and humidity to the dashboard, and, optionally, switching a pump that the dashboard or an automation can control.

The ready-to-flash sketch is [`tools/esp32/agc_device/agc_device.ino`](../tools/esp32/agc_device/agc_device.ino).

**How it works:** the ESP32 talks to the **API** (Spring Boot, port 8080) directly, never to the dashboard. Every request carries the device's secret key in an `X-Device-Key` header. The device:

1. sends readings every minute (`POST /api/v1/device/readings`);
2. if it's a controller, asks for commands every 15 seconds (`GET /api/v1/device/commands`);
3. reports how each command went (`POST /api/v1/device/commands/{id}/result`).

Alert rules and automations run on the server whenever readings arrive.

---

## 1. What you need

| Part                                            | Notes                                                       |
| ----------------------------------------------- | ----------------------------------------------------------- |
| ESP32 dev board (ESP32-WROOM-32 / DevKitC)      | Any ESP32 with Wi-Fi works                                  |
| Capacitive soil moisture sensor v1.2 or v2.0    | Avoid the cheap resistive (fork) kind: it corrodes in weeks |
| DHT22 (AM2302) temperature and humidity sensor  | Optional                                                    |
| 1-channel 5 V relay module                      | Only for a controller that switches a pump or valve         |
| USB cable (data, not charge-only), jumper wires |                                                             |
| A 2.4 GHz Wi-Fi network                         | The ESP32 can't join 5 GHz networks                         |

> **Safety:** if the pump runs on mains power (220 V), have an electrician wire the relay side, use a relay rated for the pump's current, and keep it in a waterproof box. The ESP32 side is low voltage only.

## 2. Wiring

| From               | To ESP32                                                                   |
| ------------------ | -------------------------------------------------------------------------- |
| Soil sensor VCC    | 3V3                                                                        |
| Soil sensor GND    | GND                                                                        |
| Soil sensor AOUT   | GPIO 34                                                                    |
| DHT22 VCC (pin 1)  | 3V3                                                                        |
| DHT22 DATA (pin 2) | GPIO 4, plus a 10 kΩ resistor to 3V3 (many DHT22 modules have it built in) |
| DHT22 GND          | GND                                                                        |
| Relay VCC          | 5V (VIN)                                                                   |
| Relay GND          | GND                                                                        |
| Relay IN           | GPIO 26                                                                    |

Use GPIO 32–39 (ADC1) for analog sensors: ADC2 pins stop working while Wi-Fi is on. To use other pins, change `SOIL_PIN`, `DHT_PIN` and `RELAY_PIN` in the sketch.

## 3. Install the Arduino tools

1. Install the [Arduino IDE](https://www.arduino.cc/en/software) (version 2.x).
2. Add ESP32 support: **File → Preferences → Additional boards manager URLs**, add
   `https://espressif.github.io/arduino-esp32/package_esp32_index.json`.
   Then go to **Tools → Board → Boards Manager**, search **esp32**, and install **esp32 by Espressif Systems**.
3. Install the libraries (**Tools → Manage Libraries**):
   - **ArduinoJson** by Benoit Blanchon (version 7)
   - **DHT sensor library** by Adafruit (accept the prompt to also install **Adafruit Unified Sensor**)
4. Plug in the ESP32. Choose **Tools → Board → ESP32 Dev Module** and the right **Port**.
   No port? Install the USB driver for your board's chip: CP210x or CH340.

## 4. Create the device in the dashboard

1. Sign in, and as a super admin pick the organization first. Go to **IoT → Devices → Add device**.
2. Name it (e.g. _North field probe_) and pick the type:
   - **Sensor**: only sends readings.
   - **Controller**: sends readings and runs commands (pump, valve). Pick this if you wired a relay.
3. Choose the **farm** and the **field** it's in. The field is required for automatic irrigation logging.
4. Click **Create device**. The **device key** (`agc_dev_…`) is shown **once**. Copy it now.
   Lost it? Open the device and use **Connect → New key**; the old key stops working immediately.

## 5. Make the API reachable from the ESP32

The ESP32 must reach the computer running the API.

1. Start the API as usual (`./mvnw spring-boot:run` in `agriculture/`). It listens on all network interfaces on port 8080.
2. Find the computer's local IP address:
   - macOS: `ipconfig getifaddr en0`
   - Windows: `ipconfig` (IPv4 Address)
   - Linux: `hostname -I`
3. Put the ESP32 and the computer on the **same Wi-Fi**. If a firewall prompt appears for Java, allow incoming connections.

### Test 1: the key works (on the computer running the API)

Replace the key with yours from step 4. `-i` shows the HTTP status:

```bash
curl -i -X POST http://localhost:8080/api/v1/device/readings \
  -H "X-Device-Key: agc_dev_YOUR_KEY" \
  -H "Content-Type: application/json" \
  -d '{"readings":[{"metric":"soil_moisture","value":31.5,"unit":"%"},
                  {"metric":"temperature","value":28.4,"unit":"°C"}],
       "battery":87,"rssi":-71,"firmware":"1.2.0"}'
```

It works when you get `HTTP/1.1 202` and:

```json
{
  "message": "Accepted",
  "data": {
    "accepted": 2,
    "alertsOpened": 0,
    "commandsQueued": 0,
    "pendingCommands": 0
  }
}
```

`"accepted":2` means both readings were saved. In the dashboard the device now shows **Online**, and its page shows soil moisture 31.5 % and temperature 28.4 °C.

| Result               | Meaning                                                                           |
| -------------------- | --------------------------------------------------------------------------------- |
| `202`                | Saved                                                                             |
| `401`                | Key wrong or replaced by a new one, device disabled, or its organization disabled |
| `400`                | Invalid JSON: check the brackets, and that metric names are lowercase_snake_case  |
| `Connection refused` | The API isn't running on port 8080                                                |

### Test 2: the ESP32 can reach the API (over the network)

> **`localhost` only works on the computer itself.** On the ESP32, `localhost` means the ESP32, not your computer, so the board must use your computer's **local IP**.

Run the same command with the IP from step 2 instead of `localhost`, ideally from your phone or another computer on the same Wi-Fi:

```bash
curl -i -X POST http://192.168.1.50:8080/api/v1/device/readings \
  -H "X-Device-Key: agc_dev_YOUR_KEY" -H "Content-Type: application/json" \
  -d '{"readings":[{"metric":"soil_moisture","value":40,"unit":"%"}]}'
```

`202` here means the network and firewall let devices through. If Test 1 works but Test 2 doesn't, it's the IP, a different Wi-Fi, or a firewall blocking port 8080.

> **Keep the key private.** Anyone with it can send data as this device. If you've pasted it into a chat, ticket or screenshot, open the device and use **Connect → New key**, then use the new key in the sketch.

Your local IP can change when the router restarts. Give the computer a fixed IP (a DHCP reservation in your router settings) so the ESP32 keeps finding it.

> No hardware yet? `node tools/iot-simulator.mjs --key agc_dev_… --url http://localhost:8080/api/v1` behaves like a controller, so you can try the whole flow first.

**Tip:** set `NEXT_PUBLIC_DEVICE_API_URL=http://192.168.1.50:8080/api/v1` for the dashboard (then rebuild it). Its **Connect** tab and examples will show the address devices should use.

## 6. Configure the sketch

Your Wi-Fi, API address and device key live in **`secrets.h`**, next to the sketch. Git ignores this file, so they never get committed. The sketch itself has no secrets in it.

1. In `tools/esp32/agc_device/`, copy `secrets.example.h` to `secrets.h`. Without it, the sketch won't compile, and the error tells you to make one.
2. Fill it in:

   ```cpp
   #define SECRET_WIFI_SSID "YOUR_WIFI_NAME"
   #define SECRET_WIFI_PASSWORD "YOUR_WIFI_PASSWORD"
   #define SECRET_API_URL "http://192.168.1.50:8080/api/v1"   // your computer's IP from step 5, never localhost
   #define SECRET_DEVICE_KEY "agc_dev_PASTE_YOUR_KEY_HERE"     // the key from step 4
   ```

   - `SECRET_DEVICE_KEY` is the whole key from the dashboard, including `agc_dev_` (40 characters in all).
   - `SECRET_API_URL` is the address that passed Test 2 in step 5, ending in `/api/v1` with no trailing slash.
3. In `agc_device.ino` itself, set only the hardware options:

   ```cpp
   #define HAS_PUMP 1        // 1 = controller with a relay, 0 = sensor only
   ```

   Most relay boards switch on with a LOW signal (`RELAY_ACTIVE_LOW = true`). If yours clicks on at startup and off when it should run, set it to `false`.

Don't confuse `DEVICE_KEY` with `FIRMWARE`. `FIRMWARE` is just a version label (`agc-esp32-1.0.0`) shown on the device page. The key goes only in `secrets.h`.

**The sketch checks your settings when it starts.** In the Serial Monitor (step 8) it prints them, with the key shortened, and stops with a message if one is wrong:

```
AGC Farm device agc-esp32-1.0.0
  Wi-Fi:  MyWiFi
  API:    http://localhost:8080/api/v1
  Key:    agc_dev_1AB4...
  Mode:   controller (relay on GPIO 26)
! API_URL uses localhost: on the ESP32 that's the board itself. Use your computer's local IP, e.g. http://192.168.1.50:8080/api/v1
Fix the settings above in secrets.h, then upload again.
```

It catches `localhost` in the API address, a placeholder or wrong-length key, an address not starting with `http://` or `https://`, and an unchanged Wi-Fi name.

## 7. Calibrate the soil sensor

Every capacitive sensor reads a little differently.

1. Temporarily add `Serial.println(analogRead(SOIL_PIN));` at the top of `loop()`, upload, and open **Tools → Serial Monitor** at **115200** baud.
2. Hold the sensor in dry air and note the number: that's `SOIL_DRY_RAW` (typically 3000–3500).
3. Put it in a glass of water up to the line on the board: that's `SOIL_WET_RAW` (typically 1200–1600).
4. Put both numbers in the sketch and remove the extra line.

For a pump, measure how many litres it delivers in one minute and set `PUMP_LITRES_PER_MINUTE`. That's how the device reports `waterUsed`.

## 8. Upload and watch it connect

1. Click **Upload**. If it hangs on _Connecting…_, hold the board's **BOOT** button until it starts writing.
2. Open the Serial Monitor (115200 baud). You should see:

   ```
   Connecting to MyWiFi.... connected, IP 192.168.1.73
   [readings] moisture 41.3%, temp 29.4, hum 71.0 -> HTTP 202 {"message":"Accepted","data":{"accepted":3,...}}
   ```

3. In the dashboard open **IoT → Devices**. The device is **Online**, and its page shows live readings and a history chart. The page refreshes every 10 seconds.

## 9. Alerts and automatic watering

- **Alert:** **IoT → Alerts → Rules → Add rule**. For example _Soil moisture below 25 %, Critical_. It opens an alert when a reading crosses the line, shows it in the header bell, and can resolve itself when readings recover.
- **Manual command (controllers):** open the device, **Commands → Send a command**, choose _Irrigate for a duration_ and set the minutes. The ESP32 picks it up within 15 seconds. When it finishes, the command shows **Succeeded** and an irrigation record is logged on the field.
- **Automation:** **IoT → Automations → Add automation**. For example _when soil moisture < 25 % on North field probe → IRRIGATE on Pump controller for 20 min, cooldown 60 min_. The sensor and the pump can be the same ESP32 or two different ones. The cooldown stops a dry spell from sending a command on every reading, and a new command is never sent while the last one is still running.

Commands that aren't picked up within 10 minutes expire (change with `IOT_COMMAND_TTL`). A device counts as online if it reported within the last 10 minutes (`IOT_ONLINE_WINDOW`).

## 10. Going to production

- **Use HTTPS.** Put the API behind a domain with a TLS certificate, e.g. `https://api.yourfarm.com/api/v1`. The sketch calls `setInsecure()` to get you started. For a real deployment, embed the server's root CA certificate and call `secure.setCACert(ROOT_CA)` instead, so nobody can intercept the key.
- **One key per device.** If a device is lost or a key leaks, use **New key** on that device, or disable the device. Disabled devices are rejected with `401`.
- **Power:** on battery, measure the voltage on an ADC pin, convert it to a percentage, and send it as `"battery"` (0–100). You can also use deep sleep between readings: set `READ_INTERVAL_MS` higher and wake on a timer.
- **Data retention:** readings older than `IOT_RETENTION_DAYS` (default 365) are deleted nightly.

## Troubleshooting

| Symptom                                      | Likely cause                                                                                                            |
| -------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------- |
| Stuck on `Connecting to …`                   | Wrong Wi-Fi name or password, or a 5 GHz-only network                                                                   |
| `HTTP -1` / `connection refused`             | `API_URL` uses `localhost` (use the computer's IP), wrong IP or port, API not running, or a firewall blocking port 8080 |
| `HTTP 401`                                   | Key wrong or rotated, device disabled, or its organization disabled                                                     |
| `HTTP 400`                                   | Invalid payload: metric names must be lowercase_snake_case (`soil_moisture`), at most 100 readings per request          |
| Moisture always 0 % or 100 %                 | Calibration values swapped or wrong pin (use 32–39)                                                                     |
| Temperature `nan`                            | DHT22 wiring, or a missing 10 kΩ pull-up resistor                                                                       |
| Relay works backwards                        | Flip `RELAY_ACTIVE_LOW`                                                                                                 |
| Command stays _Pending_ then _Expired_       | Device is a **Sensor** (change its type to Controller) or `HAS_PUMP` is 0                                               |
| Irrigation finished but no irrigation record | The device has no field set, or `waterUsed` was 0                                                                       |

## API reference (for other boards)

All requests go to `{API_URL}` with the header `X-Device-Key: agc_dev_…`. Responses are `{"message": …, "data": …}`.

**Send readings:** `POST /device/readings` → `202`

```json
{
  "readings": [
    { "metric": "soil_moisture", "value": 41.3, "unit": "%" },
    {
      "metric": "temperature",
      "value": 29.4,
      "unit": "°C",
      "recordedAt": "2027-01-05T08:30:00Z"
    }
  ],
  "battery": 87,
  "rssi": -64,
  "firmware": "agc-esp32-1.0.0"
}
```

- `metric` must match `^[a-z][a-z0-9_]{1,39}$`, with 1–100 readings per request.
- `recordedAt` is optional and defaults to the time the server receives it.
- `battery`, `rssi` and `firmware` are optional.
- Common metrics the dashboard labels: `soil_moisture`, `temperature`, `humidity`, `soil_temperature`, `rainfall`, `wind_speed`, `light`, `ph`, `ec`, `water_level`, `water_flow`.

The response tells you what the reading triggered:

```json
{ "accepted": 2, "alertsOpened": 0, "commandsQueued": 1, "pendingCommands": 1 }
```

**Fetch commands:** `GET /device/commands` → `200`, a list of `{ "commandId", "action", "payload", "expiresAt" }`. Fetching marks them as sent.

**Report a result:** `POST /device/commands/{commandId}/result` → `200`

```json
{
  "status": "SUCCEEDED",
  "message": "Irrigated 20 min",
  "data": { "waterUsed": 400, "moistureBefore": 22, "moistureAfter": 38 }
}
```

- `status` is `SUCCEEDED` or `FAILED`.
- For `IRRIGATE`, `PUMP_ON` and `VALVE_OPEN`, a `waterUsed` value (litres) logs an irrigation record on the device's field. The moisture values come from `data` when given, otherwise from the field's soil moisture readings.
