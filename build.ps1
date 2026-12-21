param(
    [Parameter(Mandatory)][string]$GameRoot,
    [Parameter(Mandatory)][string]$Version,
    [string]$Jdk = $env:JAVA_HOME
)
if (!$Jdk) { throw 'Specify -Jdk or set JAVA_HOME.' }
$ErrorActionPreference = 'Stop'
Push-Location $PSScriptRoot
try {
    $instance = "$GameRoot/versions/$Version"
    $mods = Get-ChildItem "$instance/mods" -Filter *.jar
    $libraries = "$GameRoot/libraries/net/fabricmc"
    $dependencies = @(
        "$instance/$Version.jar"
        "$libraries/fabric-loader/0.20.1/fabric-loader-0.20.1.jar"
        "$libraries/sponge-mixin/0.17.5+mixin.0.8.7/sponge-mixin-0.17.5+mixin.0.8.7.jar"
        ($mods | Where-Object Name -Match 'TACZ-Refabricated|forgeconfigapiport').FullName
    )
    $sources = (Get-ChildItem src/main/java -Recurse -Filter *.java).FullName
    New-Item -ItemType Directory build/libs -Force | Out-Null
    $metadata = Get-Content "$instance/$Version.json" -Raw | ConvertFrom-Json
    foreach ($library in $metadata.libraries) {
        $path = $library.downloads.artifact.path
        if ($path -and $path -notmatch "natives-|^net/fabricmc/") {
            $dependencies += "$GameRoot/libraries/$path"
        }
    }
    $configJar = ($mods | Where-Object Name -Like 'forgeconfigapiport*').FullName
    $archive = [IO.Compression.ZipFile]::OpenRead($configJar)
    try {
        $core = $archive.Entries | Where-Object FullName -Like 'META-INF/jars/core-*.jar'
        [IO.Compression.ZipFileExtensions]::ExtractToFile($core, "$PSScriptRoot/build/nightconfig-core.jar", $true)
        $dependencies += 'build/nightconfig-core.jar'
    } finally {
        $archive.Dispose()
    }
    $classes = "build/classes-$([guid]::NewGuid())"
    & "$Jdk/bin/javac.exe" "-J-Duser.language=en" --release 25 -encoding UTF-8 -proc:none -classpath ($dependencies -join ';') -d $classes $sources
    if ($LASTEXITCODE) { throw 'Compilation failed' }
    $output = 'build/libs/TaczBurstPitch-1.2.0+fabric.26.4.jar'
    & "$Jdk/bin/jar.exe" --create --file $output -C $classes . -C src/main/resources .
    if ($LASTEXITCODE) { throw 'Packaging failed' }
    Get-Item $output
} finally {
    Pop-Location
}
