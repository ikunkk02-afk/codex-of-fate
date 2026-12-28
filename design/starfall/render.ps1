# Rerender the standalone storyboard using the project's existing Windows dependencies.
$ErrorActionPreference = 'Stop'
Push-Location (Join-Path $PSScriptRoot '../..')
try {
    $cache = '.gradle/local-home/caches/modules-2/files-2.1'
    $modules = @(
        'org.lwjgl/lwjgl/3.3.3',
        'org.lwjgl/lwjgl-glfw/3.3.3',
        'org.lwjgl/lwjgl-opengl/3.3.3',
        'org.joml/joml/1.10.5'
    )
    $libraries = foreach ($module in $modules) {
        Get-ChildItem (Join-Path $cache $module) -Recurse -Filter '*.jar' |
            Where-Object { $_.Name -match '-[0-9.]+(-natives-windows)?\.jar$' }
    }
    $bin = 'build/starfall/bin'
    New-Item -ItemType Directory -Force -Path $bin | Out-Null
    $classpath = ($libraries.FullName -join ';') + ';' + $bin
    $compiler = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin/javac.exe' } else { 'javac.exe' }
    $runtime = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin/java.exe' } else { 'java.exe' }
    & $compiler -encoding UTF-8 -cp $classpath -d $bin (Get-ChildItem design/starfall/*.java).FullName
    if ($LASTEXITCODE -ne 0) { throw 'Storyboard compilation failed' }
    python design/starfall/foley.py
    if ($LASTEXITCODE -ne 0) { throw 'Sound rendering failed' }
    & $runtime --enable-native-access=ALL-UNNAMED -Xmx1G -cp $classpath Starfall movie
    if ($LASTEXITCODE -ne 0) { throw 'Movie rendering failed' }
    ffmpeg -v error -i build/starfall/Starfall.mp4 -vf "select='eq(n,22)+eq(n,105)+eq(n,205)+eq(n,247)+eq(n,329)+eq(n,380)+eq(n,482)+eq(n,639)+eq(n,684)',scale=480:-1:flags=lanczos,tile=3x3:padding=3:margin=3:color=0x0c0a10" -frames:v 1 -update 1 -y build/starfall/Storyboard.png
    if ($LASTEXITCODE -ne 0) { throw 'Contact sheet export failed' }
} finally {
    Pop-Location
}
