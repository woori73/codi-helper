# 코디 도우미 (Codi Helper) — fork of Mobilerun Portal

> **이 저장소는 [droidrun/mobilerun-portal](https://github.com/droidrun/mobilerun-portal)(AGPL-3.0)의 포크입니다.**
> **This repository is a fork of [droidrun/mobilerun-portal](https://github.com/droidrun/mobilerun-portal) (AGPL-3.0).**
> 아래 「원본 README」 이후 내용은 원본 프로젝트의 설명이며, 원본 이름·로고는 원본 프로젝트의 것입니다.
> Everything below "Original README" is the upstream project's text; its names and logos belong to the upstream project.

## 한국어

**코디 도우미**는 코디(Feel2Real의 개인 AI 비서) 사용자가 코디에게 휴대폰 일을 시켰을 때, 그 일을 하는 동안만
화면의 글과 버튼을 읽고 대신 누르는 안드로이드 앱입니다. 판단은 코디(F2R 서버)가 하고, 이 앱은 화면 읽기·누르기만 합니다.

- 휴대폰이 코디 서버로 바깥 방향 연결(`wss://feel2real.co.kr/ws/phone-portal`)을 엽니다. 원본의 공개 프로토콜을 그대로 씁니다.
- 결제·송금·삭제·보내기 같은 마지막 버튼과 비밀번호 칸은 코디 서버 코드가 막고, 사용자가 코디에서 승인해야만 진행합니다.
- 코디 앱과 F2R 서버는 이 앱과 별도 프로그램이며, 이 포크의 코드를 담지 않고 공개 프로토콜로만 대화합니다.

### 원본에서 바꾼 것

| 항목 | 내용 |
|---|---|
| 앱 id | `kr.co.feel2real.codi.helper` (원본 `com.mobilerun.portal`과 따로 설치). 코드 패키지(namespace)는 원본 그대로 |
| 이름·아이콘 | 「코디 도우미」, 코디 스타일 벡터 아이콘. 원본 로고 이미지는 앱에서 뺐습니다 |
| 화면 문구 | 첫 화면·연결 상태·알림·접근성 설명을 코디 말투 한국어로(영어 기본 문구도 함께) |
| 연결 통로 | `ConnectFromCodiActivity` 하나 추가 — 코디 앱(패키지 + 서명 SHA-256 확인)만 열 수 있고, 「코디와 연결할까요?」를 사람에게 묻고 나서 저장 |
| 떠 있는 코디 | 코디가 휴대폰을 조작하는 동안(서버 명령 마지막 뒤 10초까지)·코디와 통화 중 다른 앱으로 나갔을 때 동그란 코디 캐릭터를 다른 앱 위에 띄움. 누르면 코디로, 끌면 이동(가장자리에 붙음). 코디 앱이 앞에 오면 숨김. 접근성 오버레이 창이라 「다른 앱 위에 표시」 권한 불필요 |
| 원본 클라우드 | 로그인·API 키·크레딧·클라우드 작업 입력 화면 숨김(`CodiHelperFeatures.UPSTREAM_CLOUD = false`) |
| 자체 업데이트 | 끔(`CodiHelperFeatures.SELF_UPDATE = false`, 업데이트 주소 비움) |
| 권한 | SMS·위치·연락처·전화 상태·저장소 전체·앱 설치 권한 삭제. 그 기능(`sms/*`, `location/get`, `triggers/*`, `files/*`, `install`)은 오류로 답하고 설정 화면에서 숨김 |
| 라이선스 화면 | 설정 → 「오픈소스 라이선스」: 원본 저작권, AGPL-3.0 전문, 이 포크 소스 주소 |
| 빌드 | `.github/workflows/codi-helper-release.yml` (수동 실행으로 릴리스 APK) |

### 코디 앱과의 연결 규칙(intent 계약)

- 명시적 컴포넌트: `kr.co.feel2real.codi.helper/kr.co.feel2real.codi.helper.ConnectFromCodiActivity`
- `startActivityForResult`로만 호출(호출한 앱 확인용). extra: `url`(String), `token`(String)
- 호출 앱: 패키지 `kr.co.feel2real.codi` + 현재 서명 인증서 SHA-256 == 빌드 값 `-PcodiCertSha256=…` (비어 있으면 모두 거절)
- `url`: `wss://<허용 호스트>/ws/phone-portal`만(포트·쿼리·사용자 정보 없음). 허용 호스트는 `-PcodiAllowedHosts=`(기본 `feel2real.co.kr`)
- `token`: `f2rp_[A-Za-z0-9_-]{20,90}`
- 결과: 사람이 「연결」을 누르고 저장되면 `RESULT_OK`, 그 밖에는 `RESULT_CANCELED`. 저장 시 「다시 시작 후 자동 연결」이 켜지고 연결을 시작합니다.

### 화면 조작 권한(접근성)이 계속 켜져 있게 — 지켜야 할 것

- **접근성 서비스 이름을 바꾸지 않는다**: `kr.co.feel2real.codi.helper/com.mobilerun.portal.service.MobilerunAccessibilityService`.
  Android는 이 이름으로 「사용 중」을 기억하므로, 클래스 이름·`android:name`·앱 id를 바꾸면 업데이트한 모든 휴대폰에서 꺼진다.
  같은 서명으로 덮어 설치(업데이트)해야 한다. 지우고 다시 설치하면 접근성은 꺼진 채로 돌아온다.
- **떠 있는 코디는 접근성 서비스를 절대 넘어뜨리지 않는다**: 모든 동작을 감싸고, 오류가 나면 그 버전에서는 떠 있는 코디만 끈다
  (`CodiBubbleController.disable`, 처리 못 한 오류는 `PortalApplication`의 `CodiCrashGuard`가 끄고 넘긴다). 조작은 그대로 된다.
- **코디 서버가 상태를 묻는다**: `codi/a11y` (접근성 없이도 답함) →
  `{"state":"on|not_running|off","bound":..,"enabledInSettings":..,"bubbleDisabled":..}`.
  `not_running` = 설정에서는 켜져 있는데 시스템이 붙이지 않음(멈춤·절전) → 한 번 껐다 켜기. `off` = 꺼짐 → 「사용 중」으로 켜기.
  코디 「내 폰 연결」 화면과 대화 카드가 이것을 보고 「화면 조작 권한 꺼짐 — [켜기]」를 보인다.
- 삼성 「사용하지 않는 앱 절전/깊은 절전」에 들어가면 멈출 수 있다: 배터리 최적화 예외(0.8.8부터 한 번 요청)와
  설정 → 배터리 → 백그라운드 사용 제한 → 「절전 예외 앱」에 코디 도우미를 넣도록 안내한다(공개 API로는 이 상태를 읽을 수 없다).

### 떠 있는 코디 켜기·끄기(코디 앱 → 도우미, ContentProvider `call` 계약)

```kotlin
contentResolver.call(
    Uri.parse("content://kr.co.feel2real.codi.helper.bubble"),
    "SHOW_CODI_BUBBLE",            // 또는 "HIDE_CODI_BUBBLE"
    null,
    bundleOf("reason" to "call"),  // "call" | "task" (HIDE에서 빼면 모두 숨김)
)  // → Bundle: result = "ok" | "error", error = untrusted_caller | bad_request | accessibility_off | not_ready
```

- 호출 앱 확인: 바인더 호출 uid의 패키지가 `kr.co.feel2real.codi` 하나뿐이고, 서명 SHA-256 == 빌드 값 `-PcodiCertSha256`(연결 통로와 같은 규칙)
- `call`: 통화 중 표시(「통화 중」 꼬리표). HIDE 또는 3시간 안전 한도까지 유지, SHOW를 다시 보내면 연장
- `task`: 서버 명령 없이도 작업 표시. 10초 동안 명령이 없으면 사라짐
- 코디 앱이 앞에 있으면 언제나 숨김(이유는 남아 있어 다시 나가면 다시 보임)
- 코디 앱은 Android 11+에서 `<queries><package android:name="kr.co.feel2real.codi.helper"/></queries>`가 있어야 합니다

### AGPL-3.0 준수

- 원본 `LICENSE`와 저작권 표시를 그대로 둡니다. 이 포크의 전체 소스는 이 저장소에 공개합니다.
- 앱 안 「오픈소스 라이선스」 화면에서 원본 저작권, 라이선스 전문, 이 저장소 주소를 보여 줍니다.
- 배포하는 APK마다 그 APK를 만든 이 저장소의 커밋을 공개 상태로 둡니다.

### 빌드

```bash
./gradlew :app:assembleRelease -PcodiCertSha256=<코디 앱 서명 SHA-256> [-PcodiAllowedHosts=feel2real.co.kr]
```

릴리스 서명 키는 저장소 비밀값 `CODI_HELPER_KEYSTORE_BASE64`, `CODI_HELPER_KEYSTORE_PASSWORD`, `CODI_HELPER_KEYSTORE_KEY_ALIAS`,
`CODI_HELPER_KEYSTORE_KEY_PASSWORD`로만 넣습니다. 없으면 디버그 서명 APK(시험용)가 나옵니다.

## English

**Codi Helper** lets Codi (Feel2Real's personal AI assistant) operate the phone: only while doing a phone task the user
asked Codi for, it reads on-screen text and buttons and taps or types. The decisions are made by the Codi (F2R) server;
this app only reads and taps the screen.

What changed from upstream: distinct application id `kr.co.feel2real.codi.helper` (code namespace unchanged); name
「코디 도우미」 and a Codi-style vector icon (upstream logo images removed); Korean/English Codi wording on the screens users
see; one new entry point `ConnectFromCodiActivity` that only the Codi app (package + signing-certificate SHA-256 pinned at
build time) can open and that asks the person before saving the reverse-connection URL and token; upstream cloud sign-in,
API key, credits and cloud task UI hidden; self-updater disabled; SMS, location, contacts, phone-state, all-files storage and
package-install permissions removed (the related methods answer with an error and their settings are hidden); an
"Open source licenses" screen with the upstream copyright, the full AGPL-3.0 text and this repository's URL; and a
manual GitHub Actions workflow that builds the release APK.

AGPL-3.0 compliance: the upstream `LICENSE` and copyright notices are kept, the complete source of this fork is public in
this repository, and the app shows the license and the source URL. Codi and the F2R server are separate programs that talk
to this app only over its public protocol.

---

# Original README (upstream Mobilerun Portal)

<p align="center">
  <br><br><br>
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="./static/mobilerun-dark.png">
    <source media="(prefers-color-scheme: light)" srcset="./static/mobilerun.png">
    <img src="./static/mobilerun.png" width="full">
  </picture>
  <br><br><br>
</p>

<div align="center">

[![GitHub stars](https://img.shields.io/github/stars/droidrun/mobilerun-portal?style=social)](https://github.com/droidrun/mobilerun-portal/stargazers)
[![Discord](https://img.shields.io/discord/1360219330318696488?color=7289DA&label=Discord&logo=discord&logoColor=white)](https://discord.gg/ZZbKEZZkwK)
[![Documentation](https://img.shields.io/badge/Documentation-📕-blue)](https://docs.droidrun.ai)
[![Twitter Follow](https://img.shields.io/twitter/follow/mobilerun_ai?style=social)](https://x.com/mobilerun_ai)
[![Get it on GitHub](https://img.shields.io/badge/Get%20it%20on-GitHub-181717?logo=github&logoColor=white)](https://github.com/droidrun/mobilerun-portal/releases)

<img src="./static/mobilerun-demo.gif" alt="Mobilerun automating a phone with natural language" width="320">

</div>

## 👁️ Overview
Mobilerun Portal is an Android accessibility service that provides real-time visual feedback and data collection for UI elements on the screen. It creates an interactive overlay that highlights clickable, checkable, editable, scrollable, and focusable elements, making it an invaluable tool for UI testing, automation development, and accessibility assessment.

## ✨ Features

- Interactive overlay that highlights clickable, checkable, editable, scrollable, and focusable elements
- Local control APIs (HTTP socket server, WebSocket JSON-RPC, and ContentProvider)
- Reverse WebSocket connection for cloud control
- WebRTC screen streaming with auto-accept support
- APK install from URLs (including split APKs) with optional auto-accept
- Notification event streaming with per-event toggles

## 🚀 Usage

### ⚙️ Setup
1. Install the app on your Android device
2. Enable the accessibility service in Android Settings → Accessibility → Mobilerun Portal
3. Grant overlay permission when prompted
4. (Optional) Open **Settings** in the app to enable local servers or reverse connection

### 🔐 Auth Token (Local APIs)

Mobilerun Portal generates a local auth token for HTTP and WebSocket access.

- In the app: copy the token from the main screen
- Via ADB:
  ```bash
  adb shell content query --uri content://com.mobilerun.portal/auth_token
  ```

### 🧩 Local APIs

Mobilerun Portal exposes three local interfaces:

- HTTP socket server (default port 8080)
- WebSocket server (default port 8081)
- ContentProvider (ADB commands)

While the accessibility service runs an HTTP or WebSocket server, Portal shows a "Portal local server running" notification. To keep the servers reachable in the background, turn on **Unrestricted Battery** in Portal **Settings** → **Permissions**, or over ADB:

```bash
adb shell dumpsys deviceidle whitelist +com.mobilerun.portal
```

See [Local API](docs/local-api.md) for full details and examples.
See [Deep-link inspection](docs/deep-links.md) to discover manifest declarations or check a URI without opening an app.
See [Triggers and Events](docs/triggers.md) for trigger management methods, event taxonomy, and payload contracts.

### 📡 WebSocket Events

Mobilerun Portal streams notification events over WebSocket when enabled in Settings.

See the [WebSocket Events documentation](docs/websocket-events.md) for setup, permissions, and event formats.
See [Triggers and Events](docs/triggers.md) for the complete `EventType` and `TriggerSource` contract.

### 🌐 Reverse Connection (Cloud)

Enable reverse connection to let the device initiate an outbound WebSocket connection to a host (used by Mobilerun Cloud).

See [Reverse Connection](docs/reverse-connection.md) for configuration details and the streaming protocol.
Saved credentials survive a reboot. To reconnect automatically after a reboot or app update, turn on **Settings > Reconnect After Restart** (off by default).
Trigger JSON-RPC methods are documented in [Triggers and Events](docs/triggers.md).
The operator-facing screen-awake watchdog can also be enabled from **Settings** with **Keep Screen Awake**, or over WebSocket with `screen/keepAwake/set` and `screen/keepAwake/status`.

### 📴 Local No-Accessibility Mode

Mobilerun Portal also has an explicit no-accessibility mode for local HTTP and WebSocket hosting. This is separate from the reverse WebSocket headless fallback: reverse control already exposes a small subset when Accessibility is not ready, while local no-accessibility mode starts a foreground `PortalService` so the local servers can run without the AccessibilityService.

In no-accessibility mode, endpoints that do not need Accessibility can respond, but UI tree extraction, gestures, overlay operations, and screenshots still require the AccessibilityService and will fail normally.

```bash
# Make sure the AccessibilityService is not the owner of the local server ports.
adb shell settings put secure enabled_accessibility_services ""

# Enable no-accessibility local server mode.
adb shell content insert --uri content://com.mobilerun.portal/set_no_a11y_mode --bind enabled:b:true

# Enable local HTTP on the default port 8080, or pass a custom port.
adb shell content insert --uri content://com.mobilerun.portal/toggle_socket_server --bind enabled:b:true
adb shell content insert --uri content://com.mobilerun.portal/toggle_socket_server --bind enabled:b:true --bind port:i:8080

# Enable local WebSocket on the default port 8081, or pass a custom port.
adb shell content insert --uri content://com.mobilerun.portal/toggle_websocket_server --bind enabled:b:true
adb shell content insert --uri content://com.mobilerun.portal/toggle_websocket_server --bind enabled:b:true --bind port:i:8081

# Disable no-accessibility mode and stop the foreground PortalService.
adb shell content insert --uri content://com.mobilerun.portal/set_no_a11y_mode --bind enabled:b:false
```

### 🧭 Transport Matrix

| Capability | ADB ContentProvider | Local HTTP | Local WebSocket | Reverse WebSocket |
| --- | --- | --- | --- | --- |
| Tree/state/version/packages | Yes | Yes | Yes | Yes when Accessibility is ready; headless subset otherwise |
| Keyboard/overlay/config actions | Yes | Yes | Yes | Yes when Accessibility is ready |
| Clipboard get/set | Yes | Yes | Yes | Yes when Mobilerun Keyboard is available |
| Screenshot | No direct endpoint | Yes | Yes | Yes when Accessibility is ready |
| Deep-link discovery / resolution | Query | POST | Yes | Yes, including headless mode |
| SMS (`sms/*`) | Query + `sms/send` insert | POST | Yes | Yes, including headless mode |
| APK install | No | No | Yes | Yes |
| WebRTC streaming + signaling | No | No | No | Yes |
| `files/*` | No | Yes on Android 11+ | Yes on Android 11+ | Yes on Android 11+ |

Android 8 support is a compatibility tier. Core control, screenshots, and reverse streaming are supported on API 26+, but file operations remain Android 11+ only in the current build.

### 💻 ADB Commands (ContentProvider)

All commands use the ContentProvider authority `content://com.mobilerun.portal/`.

#### Query Commands (Reading Data)

```bash
# Test connection (ping)
adb shell content query --uri content://com.mobilerun.portal/ping

# Get app version
adb shell content query --uri content://com.mobilerun.portal/version

# Get accessibility tree as JSON (visible elements with overlay indices)
adb shell content query --uri content://com.mobilerun.portal/a11y_tree

# Get full accessibility tree with ALL properties (complete node info)
adb shell content query --uri content://com.mobilerun.portal/a11y_tree_full

# Get full tree without filtering small elements (< 1% visibility)
adb shell content query --uri 'content://com.mobilerun.portal/a11y_tree_full?filter=false'

# Get phone state as JSON (current app, focused element, keyboard visibility)
adb shell content query --uri content://com.mobilerun.portal/phone_state

# Get combined state (accessibility tree + phone state)
adb shell content query --uri content://com.mobilerun.portal/state

# Get full combined state (full tree + phone state + device context)
adb shell content query --uri content://com.mobilerun.portal/state_full

# Get full state without filtering
adb shell content query --uri 'content://com.mobilerun.portal/state_full?filter=false'

# Get list of installed launchable apps
adb shell content query --uri content://com.mobilerun.portal/packages

# Get local auth token for HTTP/WS access
adb shell content query --uri content://com.mobilerun.portal/auth_token

# Get clipboard text (requires Mobilerun Keyboard to be selected)
adb shell content query --uri content://com.mobilerun.portal/clipboard/get

# Get keep-screen-awake watchdog status
adb shell content query --uri content://com.mobilerun.portal/screen_keep_awake_status

# Get the max number of concurrent stream viewers (limit, min, max)
adb shell content query --uri content://com.mobilerun.portal/stream_session_limit

# Get the reconnect-after-restart setting
adb shell content query --uri content://com.mobilerun.portal/cloud/reconnect_after_restart
```

#### Insert Commands (Actions & Configuration)

```bash
# Keyboard text input (base64 encoded, clears field first by default)
adb shell content insert --uri content://com.mobilerun.portal/keyboard/input --bind base64_text:s:"SGVsbG8gV29ybGQ="

# Keyboard text input without clearing the field first
adb shell content insert --uri content://com.mobilerun.portal/keyboard/input --bind base64_text:s:"SGVsbG8=" --bind clear:b:false

# Clear text in focused input field
adb shell content insert --uri content://com.mobilerun.portal/keyboard/clear

# Send key event via keyboard (e.g., Enter key = 66, Backspace = 67)
adb shell content insert --uri content://com.mobilerun.portal/keyboard/key --bind key_code:i:66

# Set clipboard text
adb shell content insert --uri content://com.mobilerun.portal/clipboard/set --bind text:s:"Hello World"
adb shell content insert --uri content://com.mobilerun.portal/clipboard/set --bind text_base64:s:"SGVsbG8gV29ybGQ="

# Set overlay vertical offset (in pixels)
adb shell content insert --uri content://com.mobilerun.portal/overlay_offset --bind offset:i:100

# Toggle overlay visibility (show/hide)
adb shell content insert --uri content://com.mobilerun.portal/overlay_visible --bind visible:b:true
adb shell content insert --uri content://com.mobilerun.portal/overlay_visible --bind visible:b:false

# Configure REST API socket server port (default: 8080)
adb shell content insert --uri content://com.mobilerun.portal/socket_port --bind port:i:8090

# Enable/disable local HTTP socket server (default port: 8080)
adb shell content insert --uri content://com.mobilerun.portal/toggle_socket_server --bind enabled:b:true --bind port:i:8080
adb shell content insert --uri content://com.mobilerun.portal/toggle_socket_server --bind enabled:b:false

# Enable/disable local WebSocket server (default port: 8081)
adb shell content insert --uri content://com.mobilerun.portal/toggle_websocket_server --bind enabled:b:true --bind port:i:8081
adb shell content insert --uri content://com.mobilerun.portal/toggle_websocket_server --bind enabled:b:false

# Enable/disable the SMS gateway (default: off)
adb shell content insert --uri content://com.mobilerun.portal/sms/gateway --bind enabled:b:true
adb shell content insert --uri content://com.mobilerun.portal/sms/gateway --bind enabled:b:false

# Enable/disable explicit no-accessibility local server mode
adb shell content insert --uri content://com.mobilerun.portal/set_no_a11y_mode --bind enabled:b:true
adb shell content insert --uri content://com.mobilerun.portal/set_no_a11y_mode --bind enabled:b:false

# Enable or disable the keep-screen-awake watchdog
adb shell content insert --uri content://com.mobilerun.portal/toggle_screen_keep_awake --bind enabled:b:true
adb shell content insert --uri content://com.mobilerun.portal/toggle_screen_keep_awake --bind enabled:b:false

# Set the max number of concurrent stream viewers, the main stream included (1-5, default: 3).
# Applies to new viewers; viewers already connected keep streaming.
adb shell content insert --uri content://com.mobilerun.portal/stream_session_limit --bind limit:i:4

# Configure reverse connection (host URL + optional token/service key)
adb shell content insert --uri content://com.mobilerun.portal/configure_reverse_connection --bind url_base64:s:"d3NzOi8vYXBpLm1vYmlsZXJ1bi5haS92MS9wcm92aWRlcnMvcGVyc29uYWwvam9pbg==" --bind token_base64:s:"WU9VUl9UT0tFTg==" --bind enabled:b:true
adb shell content insert --uri content://com.mobilerun.portal/configure_reverse_connection --bind service_key_base64:s:"WU9VUl9LRVk="

# Toggle production mode UI
adb shell content insert --uri content://com.mobilerun.portal/toggle_production_mode --bind enabled:b:true

# Reconnect to the cloud after a reboot or app update (default: off; needs saved cloud credentials)
adb shell content insert --uri content://com.mobilerun.portal/cloud/reconnect_after_restart --bind enabled:b:true
adb shell content insert --uri content://com.mobilerun.portal/cloud/reconnect_after_restart --bind enabled:b:false
```

#### Common Key Codes

| Key | Code | Key | Code |
|-----|------|-----|------|
| Enter | 66 | Backspace | 67 |
| Tab | 61 | Escape | 111 |
| Home | 3 | Back | 4 |
| Up | 19 | Down | 20 |
| Left | 21 | Right | 22 |

### 📤 Data Output
Element data is returned in JSON format through the ContentProvider queries. The response includes a status field and the requested data. All responses follow this structure:

```json
{
  "status": "success",
  "result": "..."
}
```

For error responses:
```json
{
  "status": "error", 
  "error": "Error message"
}
```

## 🔧 Technical Details
- Minimum Android API level: 26 (Android 8.0) for the core compatibility tier
- File operations (`files/*`) require Android 11 or newer in the current build
- Uses Android Accessibility Service API
- Implements custom drawing overlay using Window Manager
- Supports multi-window environments
- Built with Kotlin


## 🔄 Continuous Integration

This project uses GitHub Actions for automated building and releasing.

### 📦 Automated Builds

Every push to the main branch or pull request will trigger the build workflow that:
- Builds the Android app
- Creates the APK
- Uploads the APK as an artifact in the GitHub Actions run

Tag releases (`v*`) build a single signed release APK using the
`DROIDRUN_KEYSTORE_*` GitHub Actions secrets. The published release asset is
named `com.mobilerun.portal-<version>.apk`.
