$ErrorActionPreference='Stop'
$base = Get-Content (Join-Path $PSScriptRoot 'render_communication_diagram.ps1')
Invoke-Expression ($base[0..5] -join "`n")
function roundbox($x,$y,$w,$h,$c,$r=22){$p=[Drawing.Drawing2D.GraphicsPath]::new();$d=$r*2;$p.AddArc($x,$y,$d,$d,180,90);$p.AddArc(($x+$w-$d),$y,$d,$d,270,90);$p.AddArc(($x+$w-$d),($y+$h-$d),$d,$d,0,90);$p.AddArc($x,($y+$h-$d),$d,$d,90,90);$p.CloseFigure();$br=[Drawing.SolidBrush]::new([Drawing.ColorTranslator]::FromHtml($c));$g.FillPath($br,$p);[void]$s.AppendLine("<rect x='$x' y='$y' width='$w' height='$h' rx='$r' fill='$c'/>");$br.Dispose();$p.Dispose()}
function link($x1,$x2,$y,$c,$both=$false,$thick=4){$d=if($x2 -gt $x1){1}else{-1};$p=[Drawing.Pen]::new([Drawing.ColorTranslator]::FromHtml($c),$thick);$g.DrawLine($p,$x1,$y,$x2,$y);$g.DrawLine($p,($x2-15*$d),($y-9),$x2,$y);$g.DrawLine($p,($x2-15*$d),($y+9),$x2,$y);$path="M $x1 $y H $x2 M $($x2-15*$d) $($y-9) L $x2 $y L $($x2-15*$d) $($y+9)";if($both){$g.DrawLine($p,($x1+15*$d),($y-9),$x1,$y);$g.DrawLine($p,($x1+15*$d),($y+9),$x1,$y);$path+=" M $($x1+15*$d) $($y-9) L $x1 $y L $($x1+15*$d) $($y+9)"};[void]$s.AppendLine("<path d='$path' fill='none' stroke='$c' stroke-width='$thick' stroke-linejoin='round'/>");$p.Dispose()}
$ink='#182C47';$muted='#64748B';$blue='#3264C8';$orange='#D97919';$teal='#178477'
txt '전체 시스템 구조' 70 55 52 $ink $true
txt '앱에서 신호를 보내고, 서버가 참여자에게 전달하며, DB에 주행 기록을 저장합니다.' 73 132 27 $muted
roundbox 60 225 560 655 '#EDF3FE'
roundbox 900 225 480 655 '#EEF5F4'
roundbox 1580 225 280 655 '#F1F3F7'
txt 'Android 앱' 340 265 38 $ink $true $true
txt 'Kotlin · Jetpack Compose' 340 320 25 $blue $false $true
txt '백엔드 서버' 1140 265 38 $ink $true $true
txt 'Spring Boot' 1140 320 25 $teal $false $true
txt '데이터베이스' 1720 265 32 $ink $true $true
txt 'MySQL' 1720 320 27 $muted $false $true
roundbox 95 425 490 145 '#FFFFFF' 16
roundbox 95 640 490 145 '#FFFFFF' 16
txt '선두 사용자' 340 446 30 $ink $true $true
txt '수신호 선택 · 전송' 340 497 26 $muted $false $true
txt '후미 사용자' 340 662 30 $ink $true $true
txt '수신호 수신 · 화면 표시' 340 713 26 $muted $false $true
roundbox 935 425 410 360 '#FFFFFF' 16
txt '인증 · 그룹 · 라이딩 관리' 1140 450 26 $ink $true $true
roundbox 963 530 354 105 '#FFF0D9' 16
txt '실시간 수신호 중계' 1140 557 29 $orange $true $true
txt '접속 상태 · 초대 현황 관리' 1140 680 25 $muted $false $true
link 636 884 373 $blue $true
txt 'REST API' 760 312 25 $blue $true $true
txt '요청 · 응답' 760 344 20 $muted $false $true
link 590 920 491 $orange $false 6
txt '① 수신호 전송' 750 440 25 $orange $true $true
link 920 590 706 $orange $false 6
txt '② 수신호 전달' 750 651 25 $orange $true $true
txt 'WebSocket' 750 746 24 $orange $true $true
link 1397 1563 580 $muted $true
txt '조회 · 저장' 1480 528 23 $muted $false $true
txt '사용자 계정' 1720 447 27 $ink $true $true
txt '그룹 · 멤버' 1720 527 27 $ink $true $true
txt '라이딩 정보' 1720 607 27 $ink $true $true
txt '개인 주행 기록' 1720 687 27 $ink $true $true
txt 'GPS 기반 속도 · 거리 계산' 340 818 24 $blue $false $true
txt 'JWT 인증 · REST API · WebSocket' 1140 820 22 $teal $false $true
roundbox 60 916 1800 104 '#F8FAFC' 16
txt '앱 설계' 93 940 24 $ink $true
txt '기능별 분리(feature-first)  ·  MVVM + Repository' 230 940 24 $muted
txt '기록 저장' 1105 940 24 $ink $true
txt '종료 후 최종 거리 · 평균 속도 전송' 1243 940 24 $muted
[void]$s.AppendLine('</svg>')
[IO.File]::WriteAllText((Join-Path $PSScriptRoot 'ridesync_system_architecture_draft.svg'),$s.ToString(),[Text.UTF8Encoding]::new($false))
$b.Save((Join-Path $PSScriptRoot 'ridesync_system_architecture_draft.png'),[Drawing.Imaging.ImageFormat]::Png)
$g.Dispose();$b.Dispose()
