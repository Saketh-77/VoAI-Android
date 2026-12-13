## ADDED Requirements

### Requirement: Path screen on the phone
The app SHALL draw the core's path screen: the last path sentence in large text, the nearest hazard and the watch state, and a look button and a stop button that send the same events as "What's ahead?" and "Stop walking mode". Every element SHALL have a TalkBack label. Every other screen SHALL be drawn exactly as before.

#### Scenario: Drawn from the View
- **WHEN** the core shows the path screen with a nearest hazard
- **THEN** the screen shows the last sentence, the hazard's name, distance and side, and the state, all read by TalkBack

#### Scenario: Buttons
- **WHEN** the look or stop button is pressed
- **THEN** the core receives the same event as for the spoken phrase

#### Scenario: Screen stays on
- **WHEN** the path screen is shown
- **THEN** the phone does not lock by itself, and it may lock again as soon as another screen is shown

#### Scenario: Other screens unchanged
- **WHEN** any other screen is shown
- **THEN** it looks and behaves exactly as before this change

### Requirement: Camera wakes only when needed
On the path screen the camera SHALL stay off until the user asks for a look, or stops after walking (no step for 1.2 seconds after at least 4 steps in 4 seconds), with at most one walking wake every 10 seconds. The camera and the motion sensing for walking SHALL be off on every other screen, in the background and during a phone call.

#### Scenario: Asked
- **WHEN** the core asks for a look
- **THEN** the camera starts, and the first result reaches the core within 2.5 seconds with Cloud Vision, or 1 second with the phone's models

#### Scenario: Stopped walking
- **WHEN** the user walks and then stands still on the path screen
- **THEN** the camera starts, and not again within 10 seconds for another stop

#### Scenario: Walking on
- **WHEN** the user keeps walking with no request
- **THEN** the camera stays off

#### Scenario: Leaving the screen
- **WHEN** another screen is shown, the app goes to the background, or a call starts
- **THEN** the camera, torch and motion sensing for walking stop at once

#### Scenario: Medicine camera untouched
- **WHEN** a medicine is read after leaving the path screen
- **THEN** the reading camera, aiming and torch work exactly as before this change

### Requirement: Held upright
The app SHALL look only while the camera faces forward, within 35 degrees of level in portrait, and not covered. Otherwise it SHALL report the phone as held wrong, or as in a pocket when covered, and start looking as soon as it is held right.

#### Scenario: Upright
- **WHEN** the phone is held at chest height facing forward
- **THEN** frames are sent to the core

#### Scenario: Pointing down
- **WHEN** the camera faces more than 35 degrees down or up, or the phone is in landscape
- **THEN** no frames are sent and the core is told the phone is held wrong

#### Scenario: Covered
- **WHEN** the proximity sensor is covered or the frame is black
- **THEN** no frames are sent and the core is told the phone is in a pocket

#### Scenario: Corrected
- **WHEN** the phone is then held upright within the same look
- **THEN** frames are sent again without a new request

### Requirement: Torch in the dark
When the frame's mean brightness is under 45 of 255, the app SHALL turn the torch on and keep it on until the look ends. When it is still under 30 with the torch on, the core SHALL be told it is dark.

#### Scenario: Dark street
- **WHEN** a look starts with a mean brightness of 30
- **THEN** the torch turns on and stays on until the look ends

#### Scenario: No flicker
- **WHEN** the torch makes the frame brighter than 45
- **THEN** the torch stays on

#### Scenario: Still dark
- **WHEN** the brightness stays under 30 with the torch on
- **THEN** the frames tell the core it is dark

#### Scenario: Look ends
- **WHEN** the look ends
- **THEN** the torch is off

### Requirement: Models on the phone
In phase 2, the app SHALL find hazards with an object detector and a depth model that run on the phone with no network. It SHALL check both against pinned checksums, and SHALL not store, send or log any frame while they run. When a model cannot load, it SHALL tell the core the models are missing.

#### Scenario: Offline
- **WHEN** a look runs in flight mode
- **THEN** hazards are found and alerts are given

#### Scenario: No frame leaves
- **WHEN** a look runs with the phone's models
- **THEN** no frame is written to storage, sent over the network or put in a log; only counts and timings are logged

#### Scenario: Model missing
- **WHEN** a model file is missing or its checksum differs
- **THEN** no look runs and the core is told the models are missing

### Requirement: Hazards in the walking corridor
For each frame the app SHALL report every hazard whose body overlaps a corridor 1 metre wide, from the ground to 2.1 metres high and up to 20 metres ahead, with its distance, its height plane, its side and the side the user can step to. The distance SHALL come from where the hazard meets the ground; when the phone's models run, the median depth of the inner half of its box SHALL be used too, and the nearer of the two kept.

#### Scenario: In the corridor
- **WHEN** a chair stands 5 metres straight ahead
- **THEN** it is reported at 5 metres within 20%, at body height, in the centre

#### Scenario: Off to the side
- **WHEN** a parked scooter stands 2 metres to the left of the walking line
- **THEN** it is not reported

#### Scenario: Partly in the corridor
- **WHEN** a car's centre is outside the corridor but its side is inside it
- **THEN** it is reported

#### Scenario: Head height
- **WHEN** the phone's models run and a signboard's lower edge is 1.6 metres high, 3 metres ahead
- **THEN** it is reported at head height

#### Scenario: Free side
- **WHEN** a hazard covers the left of the corridor and the right is open for 0.6 metres
- **THEN** it is reported with the right side free; with neither side open, with no free side

#### Scenario: Background bleed
- **WHEN** the phone's models run and a thin pole stands in front of a far wall
- **THEN** its distance is the pole's, not the wall's

### Requirement: Hazards without a name
From depth alone, the app SHALL report a drop in the ground within 4 metres, something at head height with open space below it within 4 metres, and anything else standing in the corridor within 10 metres that the detector does not name.

#### Scenario: Steps down
- **WHEN** stairs go down 3 metres ahead
- **THEN** a drop is reported at about 3 metres

#### Scenario: Branch
- **WHEN** a branch hangs at 1.7 metres, 2.5 metres ahead, with open space below it
- **THEN** a head-height hazard is reported

#### Scenario: Unnamed post
- **WHEN** a post the detector has no class for stands 6 metres ahead
- **THEN** it is reported with no name

#### Scenario: Flat road
- **WHEN** the corridor is flat and empty
- **THEN** nothing is reported

### Requirement: Approaching vehicle
The app SHALL report a vehicle as approaching when its box grows at a rate of 40% or more per 300 milliseconds, over at least 3 frames within 600 milliseconds, while it overlaps the corridor.

#### Scenario: Car coming
- **WHEN** a car in the corridor grows by half in 300 ms
- **THEN** it is reported as approaching

#### Scenario: Walking towards a parked car
- **WHEN** the user walks towards a parked car at normal pace
- **THEN** it is not reported as approaching

#### Scenario: Outside the corridor
- **WHEN** a car grows fast outside the corridor
- **THEN** it is not reported as approaching

### Requirement: Watch window
The app SHALL process only the newest frame, send each processed frame's hazards to the core, and end a look 3 seconds after the last hazard was seen, not earlier than 2 seconds after it started, and at most 60 seconds after it started. It SHALL tell the core how each look ended.

#### Scenario: Nothing there
- **WHEN** a look sees no hazard
- **THEN** it ends after 3 seconds and the core is told it is done

#### Scenario: Hazard stays
- **WHEN** a hazard stays in view
- **THEN** the look goes on, and ends after 60 seconds

#### Scenario: Stopped by the user
- **WHEN** the user says "Stop walking mode" during a look
- **THEN** the camera stops within 0.5 seconds and the core is told it was stopped

#### Scenario: Cloud rhythm
- **WHEN** looks use Cloud Vision
- **THEN** one photo is in flight at a time, and photos are at least 1.5 seconds apart

#### Scenario: Slow frames
- **WHEN** processing falls behind the camera
- **THEN** older frames are dropped, not queued

### Requirement: Speed, heat and battery
The app SHALL take no more than 120 ms from frame to hazard list, median, on the Galaxy A54. When it is slower, it SHALL run depth on every other frame, then fall back to the detector alone with warnings up to 10 metres. It SHALL halve its frame rate when the phone is warm, stop when it is too hot, and stop walking wakes when the battery is at 15% or less, telling the core each time.

#### Scenario: Budget
- **WHEN** looks run for 5 minutes on the Galaxy A54
- **THEN** the median from frame to hazard list is 120 ms or less, and the time is logged

#### Scenario: Slow phone
- **WHEN** the median goes over 200 ms with depth on every other frame
- **THEN** the detector runs alone and the core is told warnings go up to 10 metres

#### Scenario: Hot
- **WHEN** the phone reports a moderate, then a severe thermal status
- **THEN** the frame rate halves, then looks stop and the core is told it is too hot

#### Scenario: Low battery
- **WHEN** the battery is at 15% or less
- **THEN** walking wakes stop, looks the user asks for still run, and the core is told once

### Requirement: Cloud Vision check
In phase 1, the app SHALL send the sharpest recent frame to the server's `POST /api/path`, only while cloud help is on, and SHALL place each object found from where its box meets the floor and the tilt saved with that frame, up to 10 metres. Replies older than 2.5 seconds SHALL be thrown away, and the photo SHALL never be stored.

#### Scenario: Chair ahead
- **WHEN** the user stands still, asks "What's ahead?", and a chair stands 4 metres ahead in the corridor
- **THEN** a chair is reported at 4 metres within 20%, in near, from a cloud frame

#### Scenario: Cloud help off
- **WHEN** a look is asked for with cloud help switched off
- **THEN** no photo is sent and the core is told cloud help is off

#### Scenario: No internet
- **WHEN** the phone has no network
- **THEN** no photo is sent and the core is told there is no internet

#### Scenario: Late reply
- **WHEN** a reply arrives 3 seconds after its photo
- **THEN** it is thrown away, and the core is told the connection is slow if no reply in that look came in time

#### Scenario: Server errors
- **WHEN** the server answers `key_not_set`, `off`, `down`, `rate_limited` or `unavailable`
- **THEN** the core is told the matching reason, with `off` and `key_not_set` both reported as not set up

#### Scenario: Generic box
- **WHEN** Cloud Vision returns "Chair" and a "Furniture" box covering it
- **THEN** only the chair is reported

#### Scenario: Not on the floor
- **WHEN** an object's box ends above the horizon or at the photo's bottom edge
- **THEN** it is not reported

#### Scenario: Far away
- **WHEN** an object meets the floor more than 10 metres away
- **THEN** it is not reported

#### Scenario: Photo not kept
- **WHEN** a cloud check runs
- **THEN** the photo is not written to storage or put in a log, and is sent only to the app's own server

### Requirement: Look by shortcut or volume keys
The app SHALL offer a launcher shortcut, "What's ahead", that opens the path screen and starts a look. On the path screen only, two presses of volume down within 400 ms SHALL start a look, and a single press SHALL still lower the volume. The volume keys and the existing shortcut SHALL work as before everywhere else.

#### Scenario: Shortcut
- **WHEN** the user opens the "What's ahead" shortcut
- **THEN** the app opens on the path screen and a look starts

#### Scenario: Double press
- **WHEN** the user presses volume down twice within 400 ms on the path screen
- **THEN** a look starts and the volume does not change

#### Scenario: Single press
- **WHEN** the user presses volume down once on the path screen
- **THEN** the volume goes down one step

#### Scenario: Elsewhere unchanged
- **WHEN** the volume keys or the existing shortcut are used on any other screen
- **THEN** they do exactly what they did before this change
