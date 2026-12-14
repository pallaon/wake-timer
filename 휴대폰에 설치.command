#!/bin/zsh
set -eu
cd "${0:A:h}"
export PATH="/opt/homebrew/bin:$PATH"
print '안드로이드 휴대폰에서 USB 디버깅을 켜고 데이터 케이블로 연결하세요.'
print '휴대폰에 디버깅 허용 창이 뜨면 이 맥북을 허용하세요. 중단하려면 Control+C를 누르세요.'
adb -d wait-for-device
adb -d install -r WakeTimer.apk
print '설치가 끝났습니다. 휴대폰에서 기상 타이머를 열어 주세요.'
