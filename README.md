# 택시미터 아케이드 · Retro Taxi Meter

한국의 레트로 택시미터를 재현한 오프라인 Android 시뮬레이터 및 정산 게임입니다. 실제 운행 요금, GPS 위치, 차량 속도는 사용하지 않습니다.

| 테마 | 디자인 |
| --- | --- |
| 1990년대 | 남색 케이스, 타원형 키, 청백색 세그먼트와 호박색 표시등 |
| 2000년대 | 은색 케이스, 청록 VFD 세그먼트, 빛 번짐과 유리 반사 |
| 2010년대 | 검은 케이스, 사각 컬러 키, 밝은 청색 숫자와 초록·보라 보조 표시 |

세로 화면에서는 버튼이 미터 아래에, 넓은 가로 화면에서는 미터 옆에 배치됩니다. 선택한 테마와 게임 최고 점수는 기기에 저장됩니다.

## 사용 방법

- **주행**으로 시작하고, **할증**(+20%) 또는 **복합**(+40%)으로 모드를 바꿉니다. 숫자 키로 가상 속도를 고릅니다.
- **지불**로 금액을 확정하고 **영수증**에서 내역을 확인합니다. **빈차**는 미터를 초기화합니다.
- **목표 요금 게임**에서는 45초 이내에 목표 금액과 최대한 가까울 때 **지불**을 누릅니다. 정확히 맞추면 100점이고, 시간이 끝나면 자동 정산됩니다.

## 설치와 Android Auto

1. [GitHub Releases](https://github.com/sh-yu/retro-taxi-meter/releases)에서 APK를 받습니다. Android 8.0 이상에서 실행됩니다. 무선 디버깅으로 설치하려면 페어링한 뒤 `adb install -r retro-taxi-meter.apk`를 실행합니다.
2. Android Auto의 차량 화면은 **Android 15 이상**에서 **주차 중 게임**으로 열립니다. 차량과 휴대폰을 연결한 뒤 Android Auto 앱 목록에서 **택시미터 아케이드**를 선택합니다.
3. GitHub APK는 Google Play 외부에서 설치됩니다. 차량 화면에 앱이 표시되지 않으면 휴대폰의 Android Auto 설정에서 [개발자 모드 → 알 수 없는 소스](https://developer.android.com/training/cars/testing#allow-unknown-sources)를 켜고 Android Auto를 다시 연결합니다.

[Android Auto의 주차 중 앱 요구 사항](https://developer.android.com/training/cars/parked/auto)을 따르는 별도 차량 진입점이 포함되어 있습니다. 이 배포는 GitHub Releases용입니다.

## 소스에서 빌드

JDK 17 이상과 Android SDK 플랫폼 36을 준비하고, Android Studio에서 이 폴더를 열거나 다음 명령을 실행합니다.

```sh
./gradlew :app:assembleDebug :app:lintDebug
```

Windows에서는 `gradlew.bat`을 사용합니다. 서명된 APK를 다시 만들려면 `gradlew.bat :app:assembleRelease` 후 `scripts/sign-release.ps1`을 실행합니다. 서명 키와 Windows 계정으로 암호화한 암호 파일은 `%LOCALAPPDATA%/RetroTaxiArcade/signing`에 보관됩니다. 기존 설치의 업데이트에는 같은 서명 키가 필요합니다.
