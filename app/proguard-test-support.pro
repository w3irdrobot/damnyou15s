# The test APK links against libraries shared with the app. R8 processes the
# app first, so it cannot see how the test runner, Compose test APIs and
# test code use those libraries.
-keep class androidx.activity.** { *; }
-keep class androidx.collection.** { *; }
-keep class androidx.compose.foundation.layout.SizeKt { *; }
-keep class androidx.compose.runtime.** { *; }
-keep class androidx.compose.ui.** { *; }
-keep class androidx.concurrent.** { *; }
-keep class androidx.core.** { *; }
-keep class androidx.lifecycle.** { *; }
-keep class androidx.tracing.** { *; }
-keep class kotlin.** { *; }
-keep class kotlinx.coroutines.** { *; }

# Tests that inspect or seed persisted state reach these through the app
# container. The app's screen and navigation implementations can shrink.
-keep class io.github.w3irdrobot.damnyou15s.DamnYouApplication { *; }
-keep class io.github.w3irdrobot.damnyou15s.AppContainer { *; }
-keep class io.github.w3irdrobot.damnyou15s.data.AppDatabase { *; }
-keep class io.github.w3irdrobot.damnyou15s.data.AppDatabase$Companion { *; }
-keep class io.github.w3irdrobot.damnyou15s.data.BodyWeight { *; }
-keep class io.github.w3irdrobot.damnyou15s.data.BodyWeightRepository { *; }
-keep class io.github.w3irdrobot.damnyou15s.data.Movement { *; }
-keep class io.github.w3irdrobot.damnyou15s.data.MovementKind { *; }
-keep class io.github.w3irdrobot.damnyou15s.data.MovementUsage { *; }
-keep class io.github.w3irdrobot.damnyou15s.data.RestTimerState { *; }
-keep class io.github.w3irdrobot.damnyou15s.data.RestTimerStore { *; }
-keep class io.github.w3irdrobot.damnyou15s.data.SetEntry { *; }
-keep class io.github.w3irdrobot.damnyou15s.data.SetType { *; }
-keep class io.github.w3irdrobot.damnyou15s.data.SetValues$Distance { *; }
-keep class io.github.w3irdrobot.damnyou15s.data.SetValues$Time { *; }
-keep class io.github.w3irdrobot.damnyou15s.data.SetValues$WeightReps { *; }
-keep class io.github.w3irdrobot.damnyou15s.data.UnitSettings { *; }
-keep class io.github.w3irdrobot.damnyou15s.data.Workout { *; }
-keep class io.github.w3irdrobot.damnyou15s.data.WorkoutMovement { *; }
-keep class io.github.w3irdrobot.damnyou15s.data.WorkoutMovementWithSets { *; }
-keep class io.github.w3irdrobot.damnyou15s.data.WorkoutRepository { *; }
-keep class io.github.w3irdrobot.damnyou15s.data.WorkoutWithMovements { *; }

# Tests also call formatting helpers, render SetRow in isolation,
# explicitly start the foreground workout service, start and read a rest,
# and wait out the tap guard.
-keep class io.github.w3irdrobot.damnyou15s.format.DisplayUnits { *; }
-keep class io.github.w3irdrobot.damnyou15s.format.DistanceUnit { *; }
-keep class io.github.w3irdrobot.damnyou15s.format.TimeKt { *; }
-keep class io.github.w3irdrobot.damnyou15s.format.TypedNumbersKt { *; }
-keep class io.github.w3irdrobot.damnyou15s.format.WeightUnit { *; }
-keep class io.github.w3irdrobot.damnyou15s.notify.RestTimerController { *; }
-keep class io.github.w3irdrobot.damnyou15s.notify.WorkoutService { *; }
-keep class io.github.w3irdrobot.damnyou15s.notify.WorkoutService$Companion { *; }
-keep class io.github.w3irdrobot.damnyou15s.ui.components.SetRowKt { *; }
-keep class io.github.w3irdrobot.damnyou15s.ui.components.TapGuard { *; }
-keep class io.github.w3irdrobot.damnyou15s.ui.theme.ThemeKt { *; }
