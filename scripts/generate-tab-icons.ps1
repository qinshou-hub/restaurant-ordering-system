Add-Type -AssemblyName System.Drawing

$iconDirectory = Join-Path $PSScriptRoot '..\miniapp\images\tabbar'
New-Item -ItemType Directory -Path $iconDirectory -Force | Out-Null

function New-IconCanvas {
    $bitmap = New-Object System.Drawing.Bitmap 81, 81
    $graphics = [System.Drawing.Graphics]::FromImage($bitmap)
    $graphics.Clear([System.Drawing.Color]::Transparent)
    $graphics.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::AntiAlias
    return @($bitmap, $graphics)
}

function New-IconPen([string]$color) {
    $pen = New-Object System.Drawing.Pen ([System.Drawing.ColorTranslator]::FromHtml($color)), 5
    $pen.StartCap = [System.Drawing.Drawing2D.LineCap]::Round
    $pen.EndCap = [System.Drawing.Drawing2D.LineCap]::Round
    $pen.LineJoin = [System.Drawing.Drawing2D.LineJoin]::Round
    return $pen
}

function Save-MealIcon([string]$fileName, [string]$color) {
    $canvas = New-IconCanvas
    $bitmap = $canvas[0]
    $graphics = $canvas[1]
    $pen = New-IconPen $color

    $graphics.DrawLine($pen, 23, 15, 23, 66)
    $graphics.DrawLine($pen, 15, 15, 15, 31)
    $graphics.DrawLine($pen, 23, 15, 23, 31)
    $graphics.DrawLine($pen, 31, 15, 31, 31)
    $graphics.DrawArc($pen, 15, 24, 16, 15, 0, 180)

    $graphics.DrawEllipse($pen, 47, 14, 17, 24)
    $graphics.DrawLine($pen, 55.5, 38, 55.5, 66)

    $target = Join-Path $iconDirectory $fileName
    $bitmap.Save($target, [System.Drawing.Imaging.ImageFormat]::Png)
    $pen.Dispose()
    $graphics.Dispose()
    $bitmap.Dispose()
}

function Save-OrdersIcon([string]$fileName, [string]$color) {
    $canvas = New-IconCanvas
    $bitmap = $canvas[0]
    $graphics = $canvas[1]
    $pen = New-IconPen $color
    $path = New-Object System.Drawing.Drawing2D.GraphicsPath

    $points = [System.Drawing.Point[]]@(
        (New-Object System.Drawing.Point 20, 13),
        (New-Object System.Drawing.Point 61, 13),
        (New-Object System.Drawing.Point 61, 67),
        (New-Object System.Drawing.Point 54, 62),
        (New-Object System.Drawing.Point 47, 67),
        (New-Object System.Drawing.Point 40, 62),
        (New-Object System.Drawing.Point 33, 67),
        (New-Object System.Drawing.Point 26, 62),
        (New-Object System.Drawing.Point 20, 67)
    )
    $path.AddLines($points)
    $path.CloseFigure()
    $graphics.DrawPath($pen, $path)

    $graphics.DrawLine($pen, 29, 28, 34, 33)
    $graphics.DrawLine($pen, 34, 33, 41, 24)
    $graphics.DrawLine($pen, 46, 29, 53, 29)
    $graphics.DrawLine($pen, 29, 46, 34, 51)
    $graphics.DrawLine($pen, 34, 51, 41, 42)
    $graphics.DrawLine($pen, 46, 47, 53, 47)

    $target = Join-Path $iconDirectory $fileName
    $bitmap.Save($target, [System.Drawing.Imaging.ImageFormat]::Png)
    $path.Dispose()
    $pen.Dispose()
    $graphics.Dispose()
    $bitmap.Dispose()
}

Save-MealIcon 'menu.png' '#888888'
Save-MealIcon 'menu-active.png' '#07c160'
Save-OrdersIcon 'orders.png' '#888888'
Save-OrdersIcon 'orders-active.png' '#07c160'
