#how to get to adb
cd "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"


#how to reconnect the robot with commands
adb disconnect 192.168.43.1:5555
adb kill-server
adb start-server
adb connect 192.168.43.1:5555
adb devices