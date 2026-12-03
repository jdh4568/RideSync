Add-Type -AssemblyName System.Drawing
$b=[Drawing.Bitmap]::new(3840,2160); $g=[Drawing.Graphics]::FromImage($b); $g.ScaleTransform(2,2); $g.SmoothingMode='AntiAlias'; $g.TextRenderingHint='AntiAliasGridFit'; $g.Clear([Drawing.Color]::White)
$s=[Text.StringBuilder]::new(); [void]$s.AppendLine('<svg xmlns="http://www.w3.org/2000/svg" width="1920" height="1080"><rect width="1920" height="1080" fill="white"/>')
function box($x,$y,$w,$h,$c){$br=[Drawing.SolidBrush]::new([Drawing.ColorTranslator]::FromHtml($c));$g.FillRectangle($br,$x,$y,$w,$h);$br.Dispose();[void]$s.AppendLine("<rect x='$x' y='$y' width='$w' height='$h' fill='$c'/>")}
function txt($t,$x,$y,$z,$c,$bold=$false,$center=$false){$st=if($bold){[Drawing.FontStyle]::Bold}else{[Drawing.FontStyle]::Regular};$f=[Drawing.Font]::new('Malgun Gothic',$z,$st,[Drawing.GraphicsUnit]::Pixel);$br=[Drawing.SolidBrush]::new([Drawing.ColorTranslator]::FromHtml($c));$fmt=[Drawing.StringFormat]::new();if($center){$fmt.Alignment='Center'};$g.DrawString($t,$f,$br,[Drawing.PointF]::new($x,$y),$fmt);$a=if($center){'middle'}else{'start'};$wt=if($bold){700}else{400};$e=[Security.SecurityElement]::Escape($t);[void]$s.AppendLine("<text x='$x' y='$($y+$z)' font-family='Malgun Gothic, sans-serif' font-size='$z' font-weight='$wt' text-anchor='$a' fill='$c'>$e</text>");$f.Dispose();$br.Dispose();$fmt.Dispose()}
function arrow($y,$c,$forward){$x1=395;$x2=1525;$d=1;if(!$forward){$x1=1525;$x2=395;$d=-1};$p=[Drawing.Pen]::new([Drawing.ColorTranslator]::FromHtml($c),4);$g.DrawLine($p,$x1,$y,$x2,$y);$g.DrawLine($p,($x2-16*$d),($y-9),$x2,$y);$g.DrawLine($p,($x2-16*$d),($y+9),$x2,$y);[void]$s.AppendLine("<path d='M $x1 $y H $x2 M $($x2-16*$d) $($y-9) L $x2 $y L $($x2-16*$d) $($y+9)' fill='none' stroke='$c' stroke-width='4'/>");$p.Dispose()}
$ink='#172B45';$muted='#607089';$blue='#2964CA';$teal='#00877E'
txt 'RideSync 앱 ↔ 서버 통신 구조' 80 52 52 $ink $true
txt '요청·응답은 REST API로, 실시간 초대와 수신호는 WebSocket으로 전달합니다.' 82 128 27 $muted
box 60 235 320 700 '#EAF1FE';box 1540 235 320 700 '#E8F5F2'
box 164 340 112 168 '#FFFFFF';box 179 358 82 116 '#C9DAFB';box 202 484 36 5 $blue
box 1628 350 144 56 '#FFFFFF';box 1628 418 144 56 '#FFFFFF';box 1645 371 10 10 $teal;box 1645 439 10 10 $teal
txt 'RideSync 앱' 220 550 36 $ink $true $true;txt 'Android' 220 604 26 $blue $false $true;txt '선두 · 후미 사용자' 220 684 24 $muted $false $true;txt '화면 표시 · GPS 계산' 220 727 23 $muted $false $true
txt 'RideSync 서버' 1700 550 36 $ink $true $true;txt 'Spring Boot' 1700 604 26 $teal $false $true;txt '인증 · 상태 관리' 1700 684 24 $muted $false $true;txt '메시지 중계 · 기록 저장' 1700 727 23 $muted $false $true
function lane($y,$p,$direction,$t1,$t2,$c,$bg,$forward){box 430 $y 1060 155 $bg;txt $p 458 ($y+13) 24 $c $true;txt $direction 1350 ($y+16) 20 $muted $false $true;txt $t1 960 ($y+48) 27 $ink $false $true;txt $t2 960 ($y+87) 27 $ink $false $true;arrow ($y+137) $c $forward}
lane 235 'REST API' '앱 → 서버' '로그인·회원가입 정보 / 그룹 조회·생성·가입 처리 요청' '초대 생성·시작·취소·종료 요청 / 최종 거리·평균 속도' $blue '#F3F7FE' $true
lane 415 'REST API' '서버 → 앱' '인증 토큰(JWT)·사용자 정보 / 그룹·멤버·접속 상태' '참여 인원·주행 정보 / 개인 통계·최근 기록 / 처리 결과' $blue '#F3F7FE' $false
lane 595 'WebSocket' '앱 → 서버' '라이딩 초대 수락·거절' '선두의 실시간 수신호 (좌회전·정지·감속 등)' $teal '#F0F9F6' $true
lane 775 'WebSocket' '서버 → 앱' '초대·참여 현황 / 라이딩 시작·초대 취소 알림' '후미에게 수신호 전달 / 참여자에게 라이딩 종료 알림' $teal '#F0F9F6' $false
txt 'GPS는 앱에서 계산하며, 종료 후 최종 주행 거리(km)와 평균 속도(km/h)를 서버에 저장합니다.' 960 980 25 $muted $false $true
[void]$s.AppendLine('</svg>');[IO.File]::WriteAllText((Join-Path $PSScriptRoot 'ridesync_app_server_diagram.svg'),$s.ToString(),[Text.UTF8Encoding]::new($false));$b.Save((Join-Path $PSScriptRoot 'ridesync_app_server_diagram.png'),[Drawing.Imaging.ImageFormat]::Png);$g.Dispose();$b.Dispose()
