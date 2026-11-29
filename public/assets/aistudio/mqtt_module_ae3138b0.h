#pragma once
// ==================== MQTT (تحكم من برا البيت من غير VPN) ====================
// الـ ESP32 هو اللي بيتصل بالـ broker (اتصال خارج بس) فمفيش بورتات تتفتح في الراوتر.
// المكتبة: PubSubClient (Nick O'Leary) من Library Manager.
// Broker مجاني مقترح: HiveMQ Cloud (Serverless) -> بيدّيك host + username/password، البورت 8883 (TLS).
//
// التوبيكات (PREFIX = MQTT_PREFIX):
//   PREFIX/cmd/run       payload = رقم الأمر (id) من صفحة الويب          مثال: 3
//   PREFIX/cmd/relay/1   payload = on | off | toggle   (1 أو 2)
//   PREFIX/cmd/strip     payload = <مخرج>:<حالة>                          مثال: 2:on | 0:off
//   PREFIX/cmd/ir        payload = رقم إشارة الـ IR
//   PREFIX/cmd/say       payload = جملة (زي ما لو اتقالت بالصوت)
//   PREFIX/commands      قايمة الأوامر (id, name, cat) كـ JSON (retained) - صفحة الموبايل بتقراها
//   PREFIX/status        online / offline (retained)
//   PREFIX/state/relay/1 و /2   0 | 1 (retained)
//   PREFIX/state/strip   {"c":1,"o":[0,1,0,0],"w":[0,50.2,0,0],"v":222.0}  c = المشترك متصل (retained)
//   PREFIX/result        نتيجة آخر أمر: "run:ok" / "relay/1:fail" ...
#include <Arduino.h>
#include <WiFi.h>
#include <WiFiClientSecure.h>
#include <PubSubClient.h>

#define MQTT_HOST      "bc11c1a6.ala.eu-central-1.emqxsl.com"   // غيّره (سيبه فاضي "" لتعطيل MQTT)
#define MQTT_PORT      8883
#define MQTT_USER      "admin"                               // username من الـ broker
#define MQTT_PASS      "12345678"                               // password من الـ broker
#define MQTT_PREFIX    "youssef-va-4827"      // غيّره لاسم مميز (ده بيحمي التوبيكات مع اسم المستخدم)
#define MQTT_RETRY_MS  15000UL

static WiFiClientSecure mqttNet;
static PubSubClient mqtt(mqttNet);
static uint32_t mqttNextTry = 0;
static int8_t mqttLastRelay[2] = { -1, -1 };
static String mqttLastStrip;          // آخر حالة مشترك اتبعتت (عشان نبعت بس لما تتغير)
static uint32_t mqttStripAt = 0;
static volatile bool mqttHold = false;   // voiceTask طلبت نقفل الاتصال (عشان الذاكرة تكفي لـ Wit.ai)
static volatile bool mqttIdle = false;   // الـ loop أكدت إن الاتصال اتقفل
static bool mqttCmdsDirty = true;     // true = ابعت قايمة الأوامر (عند الاتصال وبعد أي حفظ/مسح أمر)

static bool mqttCfgOk() { return strlen(MQTT_HOST) > 0 && strstr(MQTT_HOST, "xxxxxxxx") == NULL; }

static void mqttPub(const String& sub, const String& v, bool retain = false) {
  if (!mqtt.connected()) return;
  mqtt.publish((String(MQTT_PREFIX "/") + sub).c_str(), v.c_str(), retain);
}

// بيتنادى من recordAndTranscribe قبل اتصال Wit.ai: بيقفل اتصال الـ TLS بتاع MQTT عشان الذاكرة تكفي، وبيرجع لوحده بعدها
// بتتنادى من voiceTask (مش من الـ loop): بتطلب الفصل وتستنى الـ loop تنفّذه (الكائن mqtt بتاع الـ loop لوحدها = من غير race)
void mqttPause() {
  mqttIdle = false;
  mqttHold = true;
  if (!mqttCfgOk()) return;
  uint32_t t = millis();
  while (!mqttIdle && millis() - t < 3000) vTaskDelay(pdMS_TO_TICKS(10));
}
void mqttResume() { mqttHold = false; }

static bool mqttRunId(int id) {
  CmdDoc doc(CMD_DOC_SIZE);
  if (!loadCmds(doc)) return false;
  for (JsonVariant c : doc.as<JsonArray>()) {
    if ((int)c["id"] == id) {
      Serial.println("MQTT run: " + c["name"].as<String>());
      return runCommand(c);
    }
  }
  return false;
}

// قايمة الأوامر (الأرقام والأسماء بس) عشان صفحة الموبايل تعرضها من غير ما تحفظ أرقام
static void mqttPublishCommands() {
  CmdDoc doc(CMD_DOC_SIZE);
  DynamicJsonDocument out(4096);
  JsonArray a = out.to<JsonArray>();
  if (loadCmds(doc)) {
    for (JsonVariant c : doc.as<JsonArray>()) {
      JsonObject o = a.createNestedObject();
      o["id"] = (int)c["id"];
      o["name"] = c["name"].as<String>();
      o["cat"] = c["cat"].as<String>();
    }
  }
  String j;
  serializeJson(out, j);
  String t = String(MQTT_PREFIX "/commands");
  if (mqtt.beginPublish(t.c_str(), j.length(), true)) {
    mqtt.write((const uint8_t*)j.c_str(), j.length());
    mqtt.endPublish();
  }
}

static void mqttOnMsg(char* topic, byte* payload, unsigned int len) {
  String t = topic, p;
  p.reserve(len);
  for (unsigned int i = 0; i < len; i++) p += (char)payload[i];
  p.trim();
  const String pre = String(MQTT_PREFIX "/cmd/");
  if (!t.startsWith(pre)) return;
  String c = t.substring(pre.length());
  bool ok = false;

  if (c.startsWith("relay/"))      ok = relaySet(c.substring(6).toInt(), p);
  else if (c == "run")             ok = mqttRunId(p.toInt());
  else if (c == "strip")           ok = stripAction(p);
  else if (c == "ir")              ok = irSendById(p.toInt());
  else if (c == "say") {
    p.toLowerCase();
    ok = voiceSay(p);              // بيتنفذ في voiceTask (الـ callback ده شغال جوه loop: ممنوع نحجزه)
  } else return;

  Serial.printf("MQTT cmd %s -> %s\n", c.c_str(), ok ? "ok" : "fail");
  mqttPub("result", c + (ok ? ":ok" : ":fail"));
}

static void mqttInit() {
  if (!mqttCfgOk()) { Serial.println("MQTT: disabled (set MQTT_HOST in mqtt_module.h)"); return; }
  mqttNet.setInsecure();           // نفس أسلوب Wit.ai (من غير تحقق شهادة). للأمان الأعلى: mqttNet.setCACert(...)
  mqttNet.setTimeout(6);
  mqttNet.setHandshakeTimeout(6);   // ثواني: من غيرها handshake معلّق ممكن يستنى دقايق ويحجز الـ loop
  mqtt.setServer(MQTT_HOST, MQTT_PORT);
  mqtt.setCallback(mqttOnMsg);
  mqtt.setBufferSize(512);
  mqtt.setKeepAlive(30);
  mqttNextTry = millis() + 3000;
}

static void mqttConnect() {
  String id = String(OTA_HOSTNAME) + "-" + String((uint32_t)ESP.getEfuseMac(), HEX);
  String will = String(MQTT_PREFIX "/status");
  const char* u = strlen(MQTT_USER) ? MQTT_USER : NULL;
  const char* w = strlen(MQTT_PASS) ? MQTT_PASS : NULL;
  if (mqtt.connect(id.c_str(), u, w, will.c_str(), 0, true, "offline")) {
    mqtt.publish(will.c_str(), "online", true);
    mqtt.subscribe(MQTT_PREFIX "/cmd/#");
    mqttLastRelay[0] = mqttLastRelay[1] = -1;     // اعمل publish للحالة من جديد
    mqttLastStrip = "";
    mqttCmdsDirty = true;
    Serial.println("MQTT connected");
  } else {
    Serial.printf("MQTT connect failed (state %d)\n", mqtt.state());
  }
}

// حالة المشترك (متصل؟ + حالة/واط كل مخرج + الجهد) كـ JSON
static void mqttPublishStrip() {
  String j = String("{\"c\":") + (stripReady() ? 1 : 0) + ",\"o\":[";
  for (int i = 0; i < 4; i++) { if (i) j += ","; j += stripOut[i].on ? "1" : "0"; }
  j += "],\"w\":[";
  for (int i = 0; i < 4; i++) { if (i) j += ","; j += String(stripOut[i].w, 1); }
  bool vOk = stripVolt > 0 && (millis() - stripVoltAt) < 60000UL;
  j += "],\"v\":" + String(vOk ? stripVolt : 0.0f, 1) + "}";
  if (j == mqttLastStrip) return;
  mqttLastStrip = j;
  mqttPub("state/strip", j, true);
}

// بيتنادى من loop()
static void mqttPoll() {
  if (!mqttCfgOk()) return;
  if (mqttHold) {                                      // جلسة صوتية شغالة: اقفل واستنى
    if (mqtt.connected()) mqtt.disconnect();
    mqttIdle = true;
    mqttNextTry = millis() + 1000;
    return;
  }
  mqttIdle = false;
  if (WiFi.status() != WL_CONNECTED) return;
  uint32_t now = millis();
  if (!mqtt.connected()) {
    if (vStage != 0) return;                           // مفيش handshake TLS جديد أثناء الجلسة الصوتية (ذاكرة + وقت)
    if ((int32_t)(now - mqttNextTry) >= 0) { mqttNextTry = now + MQTT_RETRY_MS; mqttConnect(); }
    return;
  }
  mqtt.loop();
  if (mqttCmdsDirty) { mqttCmdsDirty = false; mqttPublishCommands(); }
  for (int i = 0; i < 2; i++) {
    if (mqttLastRelay[i] != (int8_t)relayOn[i]) {
      mqttLastRelay[i] = relayOn[i];
      mqttPub("state/relay/" + String(i + 1), relayOn[i] ? "1" : "0", true);
    }
  }
  if ((int32_t)(now - mqttStripAt) >= 0) { mqttStripAt = now + 2000; mqttPublishStrip(); }
}
