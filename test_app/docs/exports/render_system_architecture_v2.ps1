$ErrorActionPreference='Stop'
$helpers=Get-Content (Join-Path $PSScriptRoot 'render_system_architecture.ps1')
$base=Get-Content (Join-Path $PSScriptRoot 'render_communication_diagram.ps1'); Invoke-Expression ($base[0..5] -join "`n"); Invoke-Expression ($helpers[3..4] -join "`n")
$ink='#182C47';$muted='#66758A';$blue='#3264C8';$teal='#137C73';$orange='#BD6C16'
function down($x,$y1,$y2,$c,$both=$false){$p=[Drawing.Pen]::new([Drawing.ColorTranslator]::FromHtml($c),3);$g.DrawLine($p,$x,$y1,$x,$y2);$g.DrawLine($p,($x-7),($y2-10),$x,$y2);$g.DrawLine($p,($x+7),($y2-10),$x,$y2);$path="M $x $y1 V $y2 M $($x-7) $($y2-10) L $x $y2 L $($x+7) $($y2-10)";if($both){$g.DrawLine($p,($x-7),($y1+10),$x,$y1);$g.DrawLine($p,($x+7),($y1+10),$x,$y1);$path+=" M $($x-7) $($y1+10) L $x $y1 L $($x+7) $($y1+10)"};[void]$s.AppendLine("<path d='$path' fill='none' stroke='$c' stroke-width='3'/>");$p.Dispose()}
txt '전체 시스템 구조' 65 43 48 $ink $true
txt '앱의 설계 구조 · 서버의 요청 처리와 실시간 상태 관리 · 데이터 저장' 68 111 26 $muted
roundbox 60 190 430 810 '#EDF3FE' 24
roundbox 720 190 640 810 '#EDF6F3' 24
roundbox 1550 190 310 810 '#F1F3F7' 24
txt 'Android 앱' 275 219 34 $ink $true $true
txt 'Spring Boot 서버' 1040 219 34 $ink $true $true
txt 'MySQL' 1705 219 34 $ink $true $true
roundbox 85 295 380 115 '#FFFFFF' 16
txt '프로젝트 구성' 275 312 23 $muted $false $true
txt 'feature-first' 275 350 30 $blue $true $true
txt 'MVVM + Repository' 275 453 26 $blue $true $true
roundbox 95 510 360 83 '#FFFFFF' 14
txt 'UI · Jetpack Compose' 275 534 26 $ink $true $true
down 275 603 630 $blue
roundbox 95 640 360 83 '#FFFFFF' 14
txt 'ViewModel' 275 664 28 $ink $true $true
down 275 733 760 $blue
roundbox 95 770 360 83 '#FFFFFF' 14
txt 'Repository' 275 794 28 $ink $true $true
down 275 863 890 $blue
txt 'API / WebSocket' 275 913 26 $blue $true $true
txt '프로젝트 구성' 750 283 23 $teal $true
roundbox 750 330 173 70 '#FFFFFF' 12
roundbox 950 330 157 70 '#FFFFFF' 12
roundbox 1134 330 196 70 '#FFFFFF' 12
txt 'Controller' 836 351 25 $ink $true $true
txt 'Service' 1028 351 25 $ink $true $true
txt 'Repository' 1232 351 25 $ink $true $true
link 927 945 365 $teal $false 2
link 1111 1129 365 $teal $false 2
down 1028 410 491 $teal $true
txt '상태 변경 · 알림 연계' 1048 437 22 $muted
roundbox 745 510 590 457 '#FFFFFF' 18
roundbox 745 510 590 65 '#D7EEE6' 18
txt 'WebSocket · 실시간 상태 관리' 1040 525 27 $teal $true $true
txt '서버 메모리 · ConcurrentHashMap' 1040 591 22 $muted $false $true
roundbox 765 635 550 76 '#F3F8F6' 12
txt '로그인 연결 Map' 785 641 24 $ink $true
txt '연결 ID → 사용자 · 소켓 · 만료 시각' 785 677 22 $muted
roundbox 765 724 550 76 '#F3F8F6' 12
txt '주행 연결 Map' 785 730 24 $ink $true
txt '연결 ID → 주행 · 사용자 · 역할 · 소켓' 785 766 22 $muted
roundbox 765 813 550 76 '#F3F8F6' 12
txt '라이딩 초대 Map' 785 819 24 $ink $true
txt '초대 ID → 초대 정보 · 참여 현황' 785 855 22 $muted
txt '초대·상태 알림 / 실시간 수신호 중계' 1040 916 23 $teal $true $true
link 505 735 365 $blue $true
txt 'REST API' 620 294 26 $blue $true $true
txt '요청 · 응답' 620 331 21 $muted $false $true
link 470 735 810 $orange $true 5
txt 'WebSocket' 610 739 25 $orange $true $true
txt '실시간 메시지' 610 777 20 $muted $false $true
link 1337 1535 365 $muted $true
txt 'JPA' 1440 294 25 $ink $true $true
txt '조회 · 저장' 1440 331 21 $muted $false $true
function tablecard($y,$name,$line1,$line2){roundbox 1570 $y 270 120 '#FFFFFF' 14;txt $name 1584 ($y+12) 22 $ink $true;txt $line1 1584 ($y+53) 20 $muted;txt $line2 1584 ($y+83) 20 $muted}
tablecard 295 'USER' 'ID, 로그인 ID,' '비밀번호 해시, 닉네임'
tablecard 432 'RIDING_GROUP' 'ID, 그룹명, 설명,' '정원, 그룹장 ID'
tablecard 569 'GROUP_MEMBER' '그룹 ID, 사용자 ID,' '역할, 가입 상태'
tablecard 706 'RIDE_SESSION' 'ID, 그룹 ID, 리더 ID,' '상태, 시작·종료 시각'
tablecard 843 'RIDE_SESSION_MEMBER' '주행 ID, 사용자 ID,' '역할, 거리, 평균 속도'
txt '초대 상태는 REST와 WebSocket 처리에서 함께 갱신하며, 수신호는 저장하지 않고 중계합니다.' 960 1020 22 $muted $false $true
[void]$s.AppendLine('</svg>')
[IO.File]::WriteAllText((Join-Path $PSScriptRoot 'ridesync_system_architecture_v2.svg'),$s.ToString(),[Text.UTF8Encoding]::new($false))
$b.Save((Join-Path $PSScriptRoot 'ridesync_system_architecture_v2.png'),[Drawing.Imaging.ImageFormat]::Png)
$g.Dispose();$b.Dispose()
