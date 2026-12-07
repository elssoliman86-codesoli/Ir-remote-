# NEXUS REMOTE

Universal infrared remote for Android phones with a built-in IR blaster (target: Xiaomi Redmi K50 Gaming Edition, Android 13).
Native Kotlin, Jetpack Compose, Material 3 (custom dark design system), MVVM, Room, DataStore. Fully offline.

## Honest status

| Area | Status |
|---|---|
| Source code (UI, IR, database, wizard, settings) | Written |
| Compiles / APK built | **Not verified.** The authoring environment had no Android SDK and no network, so nothing was compiled, run, or tested on a device. Expect to fix a few compile errors on the first build. |
| Tested on a real Redmi K50 Gaming | **No.** |
| IR code accuracy | See "Code database" below. Only some profiles are verified. |

Build the APKs with the included GitHub Actions workflow (`.github/workflows/build.yml`, artifacts: debug + release APK) or open the folder in Android Studio (Koala or newer, JDK 17) and run `Build > Build APK(s)`. Android Studio creates the Gradle wrapper automatically.

## Architecture

```
app/src/main/java/com/nexus/remote/
  ir/protocol/    NEC, NEC-ext, Samsung32, Sony SIRC, RC5, RC6, RAW encoders; Coolix AC state encoder
  ir/hardware/    ConsumerIrManager wrapper: hasIrEmitter, getCarrierFrequencies, transmit, honest result types
  domain/         models, IrController (single IR thread, AC state transitions)
  data/           Room (remotes, user profiles), DataStore settings, bundled JSON code database, Flipper .ir importer
  ui/components/  physical keys, circular D-pad, power key, category illustrations, per-category layouts
  ui/screens/     home, remote, AC remote, setup wizard, settings
  ui/viewmodel/   Home, Remote, Wizard, Settings view models
```

## Hardware behaviour

- Uses `ConsumerIrManager` only. Nothing is simulated.
- No emitter -> every transmit returns `NoEmitter`, the UI shows a banner, no success is reported.
- A carrier frequency the emitter cannot produce is rejected (snapped only within 2 kHz of a supported range).
- "Sent" means the signal was handed to the IR driver. Android gives no feedback from the target device, so the wizard asks the user whether the device reacted.
- The status chip shows the carrier ranges the phone reports. Check this on the K50 first: if its range does not cover 36-40 kHz, most codes will be refused.

## Code database

`app/src/main/assets/ir_database.json` is a small bundled starter set (Samsung, LG, Sony, Philips, Toshiba TVs; Coolix-family ACs). Values are protocol-native bytes. Each profile carries a confidence label shown in the wizard. **The codes were written from memory of published tables and have not been verified against real devices.** Treat them as a starting point.

For real coverage, import community files in the wizard (manufacturer step -> "Import a Flipper-IRDB .ir file"). Supported in files: NEC, NECext, Samsung32, RC5, RC6, SIRC/SIRC15/SIRC20 and raw timings. Other protocols are skipped and reported.

Add more bundled profiles by editing the JSON; the unit test checks that every non-AC profile encodes.

## Air conditioners

AC remotes send the full state on every press, so the app keeps an `AcState` per remote (persisted in Room) and transmits the whole state each time. Only the **Coolix** family is implemented, and its byte layout is from memory and unverified against hardware. Other families (Daikin, Mitsubishi, Samsung, LG, Panasonic, Gree, Sharp, Hitachi, Fujitsu, Toshiba) are listed but marked "protocol not supported" and show an explanation instead of fake buttons. Adding one means implementing `AcProtocolEncoder`.

If transmitting fails, the displayed state is rolled back so the screen never claims the unit changed.

The AC timer is an in-app auto-off: it only works while the app is open (no background service, by design).

## Not implemented

- Learning codes from another remote (phones have no IR receiver).
- Reordering buttons by drag. Layout choices are theme, button size and Full/Compact.
- A hand-built custom button editor UI. The data model supports custom profiles (`ProfileSource.CUSTOM`); only Flipper import creates profiles today.
- Release signing needs your own keystore (env vars in `app/build.gradle.kts`); without it release is signed with the debug key.
- Adaptive icon only (minSdk 26). No PNG fallback.

## First things to test on the phone

1. Settings -> IR status shows "ready" and sensible carrier ranges.
2. Wizard with a TV: send the power test, confirm the TV reacts.
3. Check `ir_database.json` codes for your own devices; fix or import a `.ir` file where they differ.
4. AC: try Coolix; if the unit ignores it, it is likely another family.
