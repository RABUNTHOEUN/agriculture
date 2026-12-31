// Copy this file to secrets.h (same folder) and fill it in.
// secrets.h is git-ignored, so your Wi-Fi password and device key never get committed.
#pragma once

#define SECRET_WIFI_SSID "YOUR_WIFI_NAME"
#define SECRET_WIFI_PASSWORD "YOUR_WIFI_PASSWORD"

// The API on your computer's local IP (macOS: ipconfig getifaddr en0). Never localhost:
// on the ESP32, localhost is the ESP32 itself.
#define SECRET_API_URL "http://192.168.1.50:8080/api/v1"

// Dashboard → IoT → Devices → Add device (shown once), or the device's Connect → New key.
// The whole key, including agc_dev_ (40 characters).
#define SECRET_DEVICE_KEY "agc_dev_PASTE_YOUR_KEY_HERE"
