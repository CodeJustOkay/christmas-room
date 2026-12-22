
Add-Type -AssemblyName System.Drawing
$dir = "C:\Users\hb511\Documents\Alma\2026-12-21\chat-mxwmawty\pico-apps\christmas-room\app\src\main\assets"
$rnd = New-Object System.Random(99)


$bmp = New-Object System.Drawing.Bitmap(512, 512)
$g = [System.Drawing.Graphics]::FromImage($bmp)
$g.Clear([System.Drawing.Color]::FromArgb(138,106,74))
$pen = New-Object System.Drawing.Pen([System.Drawing.Color]::FromArgb(26,0,0,0), 3)
for ($i=1; $i -le 8; $i++) { $g.DrawLine($pen, 0, $i*64, 512, $i*64) }
$brush = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(255,255,255,255))
$brush2 = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(20,255,255,255,255))
for ($i=0; $i -lt 8; $i++) {
  $g.FillRectangle($brush2, 0, $i*64, 512, 64)
  $x = $rnd.Next(0, 256)
  $g.FillRectangle($brush2, $x, $i*64+4, 256 + $rnd.Next(0,256), 60)
}
$gray = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(24,0,0,0))
for ($i=0; $i -lt 40; $i++) { $y = $rnd.Next(0,512); $g.FillRectangle($gray, 0, $y, 512, 2) }
$g.Dispose(); $bmp.Save("$dir\wood.png", [System.Drawing.Imaging.ImageFormat]::Png); $bmp.Dispose()


$bmp = New-Object System.Drawing.Bitmap(256, 256)
$g = [System.Drawing.Graphics]::FromImage($bmp)
$g.Clear([System.Drawing.Color]::FromArgb(74,58,44))
$pen = New-Object System.Drawing.Pen([System.Drawing.Color]::FromArgb(13,255,255,255), 5)
for ($x=0; $x -le 256; $x+=16) { $g.DrawLine($pen, $x, 0, $x, 256) }
$g.Dispose(); $bmp.Save("$dir\wall.png", [System.Drawing.Imaging.ImageFormat]::Png); $bmp.Dispose()


$bmp = New-Object System.Drawing.Bitmap(256, 256)
$g = [System.Drawing.Graphics]::FromImage($bmp)
$g.Clear([System.Drawing.Color]::FromArgb(20,58,34))
$leaf = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(255,46,107,58))
$g.FillEllipse($leaf, 0, 0, 256, 256)
for ($i=0; $i -lt 300; $i++) {
  $a = 40 + $rnd.Next(60)
  $r = 120 + $rnd.Next(80); $gr = 200 + $rnd.Next(50); $bl = 120 + $rnd.Next(60)
  $c = [System.Drawing.Color]::FromArgb($a, $r, $gr, $bl)
  $brush = New-Object System.Drawing.SolidBrush($c)
  $g.FillEllipse($brush, $rnd.Next(0,240), $rnd.Next(0,240), 4 + $rnd.Next(0,10), 4 + $rnd.Next(0,10))
}
$g.Dispose(); $bmp.Save("$dir\foliage.png", [System.Drawing.Imaging.ImageFormat]::Png); $bmp.Dispose()


$bmp = New-Object System.Drawing.Bitmap(64, 64)
$g = [System.Drawing.Graphics]::FromImage($bmp)
$g.Clear([System.Drawing.Color]::FromArgb(0,0,0,0))
$pen = New-Object System.Drawing.Pen([System.Drawing.Color]::FromArgb(204,255,255,255), 3)
$cx = 32; $cy = 32
for ($i=0; $i -lt 6; $i++) {
  $g.TranslateTransform($cx, $cy); $g.RotateTransform($i*60); $g.TranslateTransform(-$cx, -$cy)
  $g.DrawLine($pen, $cx, $cy-24, $cx, $cy+24)
  $g.DrawLine($pen, $cx, $cy-16, $cx+9, $cy-12)
  $g.DrawLine($pen, $cx, $cy+12, $cx+9, $cy+16)
}
$brush = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(255,255,255,255))
$g.FillEllipse($brush, $cx-4, $cy-4, 8, 8)
$g.Dispose(); $bmp.Save("$dir\snowflake.png", [System.Drawing.Imaging.ImageFormat]::Png); $bmp.Dispose()


$bmp = New-Object System.Drawing.Bitmap(128, 128)
$g = [System.Drawing.Graphics]::FromImage($bmp)
$g.Clear([System.Drawing.Color]::FromArgb(0,0,0,0))
$brush = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(255,255,255,255))
$g.FillEllipse($brush, 0, 0, 128, 128)
$brush2 = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(102,255,255,255))
$g.FillEllipse($brush2, 8, 8, 112, 112)
$brush3 = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(0,255,255,255))
$g.FillEllipse($brush3, 20, 20, 88, 88)
$g.Dispose(); $bmp.Save("$dir\glow.png", [System.Drawing.Imaging.ImageFormat]::Png); $bmp.Dispose()

Get-ChildItem $dir -Filter *.png | Select-Object Name, Length | Format-Table -AutoSize
