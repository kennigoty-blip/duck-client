# DUCK CLIENT

Client-side Fabric utility mod for Minecraft **1.21.11** and Java **21**.

## Current features
- Black/yellow ClickGUI, opened with **Right Shift**.
- A button to send the server command `/ah` (requires the server to provide that command).
- Save the player's current coordinates as a local waypoint.
- Remove the last saved waypoint.
- Display the last saved waypoint in the GUI.

Waypoints are currently session-only and are cleared when the game restarts.

## Build
Run `gradle build` with Java 21 installed. The mod JAR is created in `build/libs/`.

GitHub Actions also builds the project on every push to `main`. Download the `DUCK-CLIENT` artifact from the workflow run.

This project does not include anti-cheat bypasses, hidden-player ESP, or server-side exploit functionality.
