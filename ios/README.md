# 기상 타이머 iOS

iOS 17 이상용 앱과 홈 화면 위젯이다. 앱은 저장소 루트의 `index.html`을 번들에 포함해 기상 타이머, 원형 타이머, 활동 기록과 합계를 제공한다. 위젯은 기상 후 경과 시간 또는 마지막 측정 결과를 보여준다.

## 실행

1. Xcode에서 `WakeTimer.xcodeproj`를 열고 `WakeTimer` 스킴을 선택한다.
2. iPhone 시뮬레이터를 실행 대상으로 선택한다. 실기기에서는 앱과 위젯 대상에 같은 Apple Developer 팀을 지정한다.
3. `kr.personal.waketime.ios`를 사용할 수 없으면 프로젝트 설정의 `WAKE_BUNDLE_ID`를 변경한다. 앱과 위젯에서 자동으로 파생되는 `group.<앱 번들 ID>` App Group을 등록하고 활성화한다.
4. 앱에서 기상 측정을 시작한 후 iPhone 홈 화면에서 기상 타이머 위젯을 추가한다.

변경된 `project.yml`을 프로젝트에 반영하려면 이 디렉터리에서 `xcodegen generate`를 실행한다. Safari 웹앱의 기록과 iOS 앱에서 생성한 기록은 각각의 저장 공간에 보관된다.
