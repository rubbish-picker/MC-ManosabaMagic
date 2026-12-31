ManosabaMagic server launch helper

Use:
.\gradlew.bat watchdogServer
1) For IDEA/dev:
   - Run server\hiro-server-watchdog.bat
   - It will fallback to ..\gradlew.bat runServer
   - Dev server uses run-server\ (separate from client run\)
   - Dev server port is forced to 25566

2) For packaged dedicated server:
   - Put the NeoForge dedicated server files in:
       server\dedicated\
   - Ensure server\dedicated\run.bat exists
   - Run server\hiro-server-watchdog.bat

Restart behavior:
- Exit code 42: watchdog restarts automatically (timeline rollback restart)
- Other exit code: watchdog stops

Grant operator without console command:
1) Let player join once (so run-server\usercache.json contains this player)
2) Run:
   server\grant-op.bat <playerName>
3) Restart server
