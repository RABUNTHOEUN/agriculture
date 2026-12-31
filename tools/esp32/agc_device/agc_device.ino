/*
 * AGC Farm device firmware for ESP32 (Arduino).
 *
 * - Sends soil moisture, temperature and humidity to the AGC API every READ_INTERVAL_MS.
 * - With HAS_TANK_SENSOR 1, an HC-SR04 ultrasonic sensor above a tank sends water_level (%).
 * - Controllers (HAS_PUMP 1) also fetch commands every POLL_INTERVAL_MS and drive a relay:
 *   IRRIGATE {durationMinutes}, PUMP_ON, PUMP_OFF, VALVE_OPEN, VALVE_CLOSE.
 *   After IRRIGATE it reports waterUsed + moistureBefore/After, which logs an irrigation record.
 *
 * Libraries (Arduino IDE → Library Manager): "ArduinoJson" by Benoit Blanchon (v7),
 * "DHT sensor library" by Adafruit (+ "Adafruit Unified Sensor").
 *
 * Setup guide: agriculture/docs/esp32-setup.md
 *
 * Your Wi-Fi, API address and device key go in secrets.h (copy secrets.example.h), which git
 * ignores. On start the sketch prints its settings and warns about common mistakes.
 */
#include <WiFi.h>
#include <HTTPClient.h>
#include <WiFiClientSecure.h>
#include <ArduinoJson.h>
#include <DHT.h>

// ---------- 1. Your settings: edit secrets.h, not this block ----------
#if __has_include("secrets.h")
#include "secrets.h"
#else
#error "Copy secrets.example.h to secrets.h (same folder) and fill in your Wi-Fi, API address and device key"
#endif

const char *WIFI_SSID = SECRET_WIFI_SSID;
const char *WIFI_PASSWORD = SECRET_WIFI_PASSWORD;
// The API itself (not the dashboard), on your computer's local IP: http://<computer-IP>:8080/api/v1
const char *API_URL = SECRET_API_URL;
// The device's secret key (agc_dev_ + 32 characters), from the dashboard
const char *DEVICE_KEY = SECRET_DEVICE_KEY;
// This firmware's version, shown on the device page. Not the key.
const char *FIRMWARE = "agc-esp32-1.0.0";

#define HAS_PUMP 1        // 1 = controller with a relay, 0 = sensor only
#define HAS_TANK_SENSOR 1 // 1 = HC-SR04 water level sensor on a tank, 0 = none

// ---------- 2. Wiring ----------
const int SOIL_PIN = 34;            // capacitive soil sensor AOUT (ADC1 pin: 32-39)
const int DHT_PIN = 4;              // DHT22 data
const int RELAY_PIN = 26;           // relay IN (pump or valve)
const bool RELAY_ACTIVE_LOW = true; // most relay boards switch on with LOW
const int TRIG_PIN = 5;             // HC-SR04 TRIG
const int ECHO_PIN = 18;            // HC-SR04 ECHO, through a voltage divider (5 V -> 3.3 V)

// Tank calibration: distance from the sensor down to the water, in cm (see the guide)
const float TANK_EMPTY_CM = 150.0; // when the tank is empty (sensor to the bottom)
const float TANK_FULL_CM = 20.0;   // when it's full (keep >= 20: the HC-SR04 can't measure closer)
#define TANK_DEBUG 1               // 1 = print every ping in the Serial Monitor, 0 = only the result

// Soil sensor calibration: raw reading in dry air and in a glass of water (see the guide)
const int SOIL_DRY_RAW = 3200;
const int SOIL_WET_RAW = 1300;
// Pump flow, used to report waterUsed (measure: litres filled in one minute)
const float PUMP_LITRES_PER_MINUTE = 20.0;

// ---------- 3. Timing ----------
const unsigned long READ_INTERVAL_MS = 60UL * 1000; // send readings every minute
const unsigned long POLL_INTERVAL_MS = 15UL * 1000; // check for commands every 15 s

DHT dht(DHT_PIN, DHT22);
unsigned long lastRead = 0, lastPoll = 0;

// The running IRRIGATE command, if any
long activeCommandId = -1;
unsigned long irrigateUntil = 0, irrigateStarted = 0;
float moistureBefore = NAN;

void setRelay(bool on)
{
  digitalWrite(RELAY_PIN, (on ^ RELAY_ACTIVE_LOW) ? HIGH : LOW);
}

float readSoilMoisture()
{
  long sum = 0;
  for (int i = 0; i < 10; i++)
  {
    sum += analogRead(SOIL_PIN);
    delay(5);
  }
  float raw = sum / 10.0;
  float pct = (SOIL_DRY_RAW - raw) * 100.0 / (SOIL_DRY_RAW - SOIL_WET_RAW);
  return constrain(pct, 0, 100);
}

// Explains a failed connection: the status, then the networks the board can actually see
void explainWifiFailure()
{
  wl_status_t status = WiFi.status();
  if (status == WL_NO_SSID_AVAIL)
    Serial.printf("  Network \"%s\" not found: check the name (case-sensitive), that it's 2.4 GHz, and that the board is in range\n", WIFI_SSID);
  else if (status == WL_CONNECT_FAILED)
    Serial.println("  Connection refused: most likely a wrong password");
  else
    Serial.printf("  Wi-Fi status %d: no answer from the router (weak signal, wrong password, or 5 GHz only)\n", status);

  // A scan fails while a connection attempt is still running
  WiFi.disconnect();
  delay(200);
  Serial.println("  2.4 GHz networks this board can see:");
  int n = WiFi.scanNetworks();
  bool found = false;
  for (int i = 0; i < n; i++)
  {
    Serial.printf("    %-32s signal %d dBm%s\n", WiFi.SSID(i).c_str(), WiFi.RSSI(i),
                  WiFi.SSID(i) == WIFI_SSID ? "  <- yours" : "");
    found = found || WiFi.SSID(i) == WIFI_SSID;
  }
  if (n < 0)
    Serial.printf("    (scan failed, error %d)\n", n);
  else if (n == 0)
    Serial.println("    (none: the Wi-Fi radio hears nothing. Usually power: unplug the relay and sensors, try another USB port or cable)");
  else if (!found)
    Serial.printf("  \"%s\" isn't in the list: it may be 5 GHz only. Use the router's 2.4 GHz network\n", WIFI_SSID);
  WiFi.scanDelete();
}

void connectWifi()
{
  static unsigned long lastAttempt = 0;
  static bool explained = false;
  if (WiFi.status() == WL_CONNECTED)
    return;
  // Don't start a new attempt while the last one may still be running
  if (lastAttempt != 0 && millis() - lastAttempt < 30000)
    return;
  lastAttempt = millis();

  Serial.printf("Connecting to %s", WIFI_SSID);
  WiFi.disconnect(true);
  delay(100);
  WiFi.mode(WIFI_STA);
  WiFi.begin(WIFI_SSID, WIFI_PASSWORD);
  for (int i = 0; i < 40 && WiFi.status() != WL_CONNECTED; i++)
  {
    delay(500);
    Serial.print(".");
  }
  if (WiFi.status() == WL_CONNECTED)
  {
    Serial.println(" connected, IP " + WiFi.localIP().toString() + ", signal " + String(WiFi.RSSI()) + " dBm");
    explained = false;
    return;
  }
  Serial.println(" failed (retrying every 30 s)");
  if (!explained)
  {
    explainWifiFailure();
    explained = true;
  }
}

// Sends a request with the device key. Returns the HTTP status (negative = network error).
int callApi(const char *method, const String &path, const String &body, String &response)
{
  String url = String(API_URL) + path;
  HTTPClient http;
  WiFiClientSecure secure;
  if (url.startsWith("https"))
  {
    secure.setInsecure(); // for production, use secure.setCACert(ROOT_CA) instead
    http.begin(secure, url);
  }
  else
  {
    http.begin(url);
  }
  http.setTimeout(10000);
  http.addHeader("X-Device-Key", DEVICE_KEY);
  http.addHeader("Content-Type", "application/json");
  int status = strcmp(method, "GET") == 0 ? http.GET() : http.POST(body);
  response = status > 0 ? http.getString() : http.errorToString(status);
  http.end();
  if (status == 401)
    Serial.println("401: device key unknown or device disabled - check DEVICE_KEY in the dashboard");
  return status;
}

// Distance to the water in cm: median of 5 pings, NAN if there's no echo
float readDistanceCm()
{
  float samples[5];
  int n = 0;
  for (int i = 0; i < 5; i++)
  {
    digitalWrite(TRIG_PIN, LOW);
    delayMicroseconds(2);
    digitalWrite(TRIG_PIN, HIGH);
    delayMicroseconds(10);
    digitalWrite(TRIG_PIN, LOW);
    unsigned long us = pulseIn(ECHO_PIN, HIGH, 30000); // 30 ms: about 5 m
    if (us > 0)
      samples[n++] = us * 0.0343 / 2; // speed of sound, there and back
#if TANK_DEBUG
    if (us > 0)
      Serial.printf("[tank] ping %d: %lu us = %.1f cm\n", i + 1, us, us * 0.0343 / 2);
    else
      Serial.printf("[tank] ping %d: no echo\n", i + 1);
#endif
    delay(60); // let the last echo die out
  }
  if (n == 0)
    return NAN;
  for (int i = 1; i < n; i++) // insertion sort, then take the middle
    for (int j = i; j > 0 && samples[j] < samples[j - 1]; j--)
    {
      float t = samples[j];
      samples[j] = samples[j - 1];
      samples[j - 1] = t;
    }
  return samples[n / 2];
}

void sendReadings()
{
  float moisture = readSoilMoisture();
  float temperature = dht.readTemperature();
  float humidity = dht.readHumidity();

  JsonDocument doc;
  JsonArray readings = doc["readings"].to<JsonArray>();
  JsonObject m = readings.add<JsonObject>();
  m["metric"] = "soil_moisture";
  m["value"] = moisture;
  m["unit"] = "%";
  if (!isnan(temperature))
  {
    JsonObject t = readings.add<JsonObject>();
    t["metric"] = "temperature";
    t["value"] = temperature;
    t["unit"] = "°C";
  }
  if (!isnan(humidity))
  {
    JsonObject h = readings.add<JsonObject>();
    h["metric"] = "humidity";
    h["value"] = humidity;
    h["unit"] = "%";
  }
#if HAS_TANK_SENSOR
  float distance = readDistanceCm();
  if (!isnan(distance))
  {
    float level = constrain((TANK_EMPTY_CM - distance) * 100.0 / (TANK_EMPTY_CM - TANK_FULL_CM), 0, 100);
    JsonObject w = readings.add<JsonObject>();
    w["metric"] = "water_level";
    w["value"] = round(level * 10) / 10.0;
    w["unit"] = "%";
    JsonObject d = readings.add<JsonObject>();
    d["metric"] = "water_distance";
    d["value"] = round(distance * 10) / 10.0;
    d["unit"] = "cm";
    Serial.printf("[tank] distance %.1f cm -> water level %.1f%%\n", distance, level);
  }
  else
  {
    Serial.println("[tank] no echo from the HC-SR04: check wiring and the voltage divider on ECHO");
  }
#endif
  doc["rssi"] = WiFi.RSSI();
  doc["firmware"] = FIRMWARE;
  // doc["battery"] = 87;          // 0-100, if you run on a battery and measure it

  String body, response;
  serializeJson(doc, body);
  int status = callApi("POST", "/device/readings", body, response);
  Serial.printf("[readings] moisture %.1f%%, temp %.1f, hum %.1f -> HTTP %d %s\n", moisture, temperature, humidity, status, response.c_str());
}

void reportResult(long commandId, const char *status, const String &message, float waterUsed, float before, float after)
{
  JsonDocument doc;
  doc["status"] = status; // SUCCEEDED or FAILED
  doc["message"] = message;
  if (waterUsed > 0)
  {
    JsonObject data = doc["data"].to<JsonObject>();
    data["waterUsed"] = waterUsed; // litres; with the moistures this logs an irrigation record
    if (!isnan(before))
      data["moistureBefore"] = before;
    if (!isnan(after))
      data["moistureAfter"] = after;
  }
  String body, response;
  serializeJson(doc, body);
  int code = callApi("POST", "/device/commands/" + String(commandId) + "/result", body, response);
  Serial.printf("[result] #%ld %s -> HTTP %d\n", commandId, status, code);
}

void pollCommands()
{
  String response;
  int status = callApi("GET", "/device/commands", "", response);
  if (status != 200)
  {
    Serial.printf("[commands] HTTP %d %s\n", status, response.c_str());
    return;
  }

  JsonDocument doc;
  if (deserializeJson(doc, response))
    return;
  for (JsonObject cmd : doc["data"].as<JsonArray>())
  {
    long id = cmd["commandId"];
    String action = cmd["action"].as<String>();
    Serial.printf("[commands] #%ld %s\n", id, action.c_str());

    if (action == "IRRIGATE")
    {
      if (activeCommandId >= 0)
      {
        reportResult(id, "FAILED", "Already irrigating", 0, NAN, NAN);
        continue;
      }
      int minutes = cmd["payload"]["durationMinutes"] | 15;
      moistureBefore = readSoilMoisture();
      activeCommandId = id;
      irrigateStarted = millis();
      irrigateUntil = irrigateStarted + minutes * 60000UL;
      setRelay(true); // the result is reported when the time is up (see loop)
    }
    else if (action == "PUMP_ON" || action == "VALVE_OPEN")
    {
      setRelay(true);
      reportResult(id, "SUCCEEDED", action + " done", 0, NAN, NAN);
    }
    else if (action == "PUMP_OFF" || action == "VALVE_CLOSE")
    {
      setRelay(false);
      reportResult(id, "SUCCEEDED", action + " done", 0, NAN, NAN);
    }
    else
    {
      reportResult(id, "FAILED", "Unsupported action " + action, 0, NAN, NAN);
    }
  }
}

void finishIrrigation()
{
  setRelay(false);
  float minutes = (millis() - irrigateStarted) / 60000.0;
  float litres = minutes * PUMP_LITRES_PER_MINUTE;
  delay(30000); // let the water soak in before measuring again
  float after = readSoilMoisture();
  reportResult(activeCommandId, "SUCCEEDED", "Irrigated " + String(minutes, 1) + " min", litres, moistureBefore, after);
  activeCommandId = -1;
}

// Prints the settings (key masked) and warns about the usual setup mistakes. Returns false if
// the device can't work as configured.
bool checkSettings()
{
  String url = API_URL;
  String key = DEVICE_KEY;
  Serial.println();
  Serial.println("AGC Farm device " + String(FIRMWARE));
  Serial.println("  Wi-Fi:  " + String(WIFI_SSID));
  Serial.println("  API:    " + url);
  Serial.println("  Key:    " + (key.length() > 12 ? key.substring(0, 12) + "..." : key));
  Serial.println(HAS_PUMP ? "  Mode:   controller (relay on GPIO " + String(RELAY_PIN) + ")" : "  Mode:   sensor");

  bool ok = true;
  if (String(WIFI_SSID) == "YOUR_WIFI_NAME")
  {
    Serial.println("! Set SECRET_WIFI_SSID and SECRET_WIFI_PASSWORD in secrets.h");
    ok = false;
  }
  if (url.indexOf("localhost") >= 0 || url.indexOf("127.0.0.1") >= 0)
  {
    Serial.println("! API_URL uses localhost: on the ESP32 that's the board itself. Use your computer's local IP, e.g. http://192.168.1.50:8080/api/v1");
    ok = false;
  }
  if (!url.startsWith("http://") && !url.startsWith("https://"))
  {
    Serial.println("! API_URL must start with http:// or https://");
    ok = false;
  }
  if (!url.endsWith("/api/v1"))
  {
    Serial.println("! API_URL should end with /api/v1 (no trailing slash)");
  }
  if (key.indexOf("PASTE_YOUR_KEY") >= 0)
  {
    Serial.println("! Paste your device key into SECRET_DEVICE_KEY in secrets.h (dashboard: IoT -> Devices)");
    ok = false;
  }
  else if (!key.startsWith("agc_dev_") || key.length() != 40)
  {
    Serial.println("! The device key should be agc_dev_ followed by 32 characters (40 in all). Copy it again from the dashboard");
    ok = false;
  }
  return ok;
}

bool settingsOk = false;

void setup()
{
  Serial.begin(115200);
  delay(500); // let the Serial Monitor attach
  pinMode(RELAY_PIN, OUTPUT);
  pinMode(TRIG_PIN, OUTPUT);
  pinMode(ECHO_PIN, INPUT);
  digitalWrite(TRIG_PIN, LOW);
  setRelay(false);
  analogReadResolution(12);
  dht.begin();
  settingsOk = checkSettings();
  if (!settingsOk)
  {
    Serial.println("Fix the settings above in secrets.h, then upload again.");
    return;
  }
  connectWifi();
}

void loop()
{
  if (!settingsOk)
  {
    delay(1000);
    return;
  }
  connectWifi();
  if (WiFi.status() != WL_CONNECTED)
  {
    delay(5000);
    return;
  }

  unsigned long now = millis();
  if (activeCommandId >= 0 && (long)(now - irrigateUntil) >= 0)
    finishIrrigation();
  if (lastRead == 0 || now - lastRead >= READ_INTERVAL_MS)
  {
    lastRead = now;
    sendReadings();
  }
#if HAS_PUMP
  if (now - lastPoll >= POLL_INTERVAL_MS)
  {
    lastPoll = now;
    pollCommands();
  }
#endif
  delay(100);
}
