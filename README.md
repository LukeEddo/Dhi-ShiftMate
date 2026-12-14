# DHI ShiftMate

A personal Android work roster, timekeeping, and earnings tracker.

## Foundation

- Package: `com.deathhound.shiftmate`
- Java 17, portrait orientation, offline-first, with no runtime permissions
- Large black-and-orange controls for clocking in/out and tracking paid or unpaid breaks
- Active shift and latest completed-shift duration persist locally
- Initial interface is a functional foundation; detailed screens will follow SDJ's designs

Roster import and editing, pay calculations, payday tracking, payslip comparisons,
and DHI HQ integration are planned for later development.

## Build

GitHub Actions workflow **Build DHI ShiftMate APK** builds an unsigned debug APK,
which Android signs with the standard debug key. Download the
`DHI-ShiftMate-debug` artifact from a successful workflow run.

## Team

- Luke — CEO and field testing
- SDJ — Design and specifications
- Bob Wolf — Roster intelligence and quality control
- Jed — Development and builds

## Official motto

> I'm not here coz I want to be, I'm here coz I need money to live.
