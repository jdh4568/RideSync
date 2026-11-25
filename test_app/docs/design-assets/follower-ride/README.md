# 후미 화면 원본 자산

Figma `vdeCHSAx4g9YRVDcyfF7Sh`, `235:2930`의 디자인 컨텍스트에서 제공한 SVG를 2026-11-25에 다운로드했다. Android Studio 번들 `Svg2Vector.parseSvgToXml`로 `app/src/main/res/drawable/follower_*.xml`에 변환했다. 원본 경로·색상·비율은 수작업으로 수정하지 않았으며 런타임 URL·새 라이브러리는 사용하지 않는다.

| 자산 | 원본 레이어 | 원본 크기 | FollowerRideScreen 사용 슬롯 |
|---|---|---|---|
| follower_member | 301:254, tdesign:member-filled | 24×24 | 후미 배지, 24×24dp |
| follower_voice | 238:2998, flowbite:volume-up-outline | 24×24 | 음성 안내, 24×24dp |
| follower_vibration | 298:84, Vector | 24×18 | 진동, 24×18dp |
| follower_warning | 300:219, emojione:warning | 100×100 | 노면 주의 최신 신호, 100×100dp |

상단 자전거는 기존 `ride_bike` 51×51dp를 재사용한다. 다른 7종 신호는 `RideSignalVisuals.kt`로 옮긴 기존 선두 도형 조합·라벨을 재사용한다. 후미에서는 그림의 종횡비를 유지하여 100dp 슬롯 안에 표시한다. 구분선은 Compose Divider이다. 빈 아이콘 컨테이너는 자산으로 사용하지 않는다.

모든 원본·변환 파일의 비어 있지 않은 상태, XML 파싱, 원본 크기와 viewport 일치, 화면의 사용 지점을 확인했다. 실제 렌더링 결과는 [개발계획](../../FOLLOWER_RIDE_DEVELOPMENT_PLAN.md)의 1단계 검증 기록을 따른다.
