# Minerva 0.5/0.6

Virtual world catalog: Praia and Cinema only, plus separate camera control. Legacy world choices migrate to Praia; camera and cinema IDs are preserved. Beach is a static shader-generated 360 panorama (no animated surf or positional parallax). Cinema remains a static procedural panorama.

Two explicit workspace slots store up to three component IDs, relative angular placement, distance, dimensions, scale, and minimized state in private preferences. Restore reopens missing installed apps if Shizuku is connected and capacity allows; it never closes unrelated windows. It does not save app contents, unsaved documents, or ARCore anchors across sessions. Saving overwrites the selected slot. Real apps may request orientation changes after launch.

Adaptive stereo rendering uses 0.85/1.0/1.2/1.4x internal resolution, two bad samples to reduce quality and three/five good samples to recover. Thermal limits cap quality, existing camera shutdown and critical exit remain. Auto, sharpness preference and economy are exposed in workspace UI. Metrics are sampled from actual frame intervals; workspace text shows the latest sample when the panel is built. No FPS or battery improvement has been measured on S24 FE. Mono is unchanged. No wearable code changed.
