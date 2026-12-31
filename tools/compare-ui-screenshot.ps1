param(
    [Parameter(Mandatory = $true)]
    [string] $Reference,

    [Parameter(Mandatory = $true)]
    [string] $Candidate,

    [int] $SampleStep = 2,

    [int] $CropX = 0,

    [int] $CropY = 0,

    [int] $CropWidth = 0,

    [int] $CropHeight = 0
)

Add-Type -AssemblyName System.Drawing

$refPath = Resolve-Path -LiteralPath $Reference
$candPath = Resolve-Path -LiteralPath $Candidate
$refImage = [System.Drawing.Bitmap]::FromFile($refPath)
$candImage = [System.Drawing.Bitmap]::FromFile($candPath)

try {
    $startX = [Math]::Max(0, $CropX)
    $startY = [Math]::Max(0, $CropY)
    $limitWidth = [Math]::Min($refImage.Width, $candImage.Width)
    $limitHeight = [Math]::Min($refImage.Height, $candImage.Height)
    $width = if ($CropWidth -gt 0) { [Math]::Min($CropWidth, $limitWidth - $startX) } else { $limitWidth - $startX }
    $height = if ($CropHeight -gt 0) { [Math]::Min($CropHeight, $limitHeight - $startY) } else { $limitHeight - $startY }
    $step = [Math]::Max(1, $SampleStep)
    $count = 0L
    $sum = 0.0
    $max = 0.0

    for ($y = $startY; $y -lt $startY + $height; $y += $step) {
        for ($x = $startX; $x -lt $startX + $width; $x += $step) {
            $a = $refImage.GetPixel($x, $y)
            $b = $candImage.GetPixel($x, $y)
            $diff = ([Math]::Abs($a.R - $b.R) + [Math]::Abs($a.G - $b.G) + [Math]::Abs($a.B - $b.B)) / 3.0
            $sum += $diff
            if ($diff -gt $max) {
                $max = $diff
            }
            $count++
        }
    }

    $average = if ($count -gt 0) { $sum / $count } else { 255.0 }
    $similarity = [Math]::Max(0.0, 1.0 - ($average / 255.0))

    [PSCustomObject]@{
        reference = $refPath.Path
        candidate = $candPath.Path
        referenceSize = "$($refImage.Width)x$($refImage.Height)"
        candidateSize = "$($candImage.Width)x$($candImage.Height)"
        comparedSize = "$($width)x$($height)"
        crop = "$($startX),$($startY),$($width),$($height)"
        sampleStep = $step
        averageRgbDiff = [Math]::Round($average, 3)
        maxRgbDiff = [Math]::Round($max, 3)
        similarity = [Math]::Round($similarity, 5)
    } | ConvertTo-Json
}
finally {
    $refImage.Dispose()
    $candImage.Dispose()
}
