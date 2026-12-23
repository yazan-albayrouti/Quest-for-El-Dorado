
# Quest for El Dorado

A desktop board game adaptation developed as part of a collaborative software engineering project at TU Dortmund University.

**Project status:** In development  
**Project type:** University team project

## Features

- Local multiplayer (Hotseat)
- Interactive game board with player figures
- Card-based movement and game mechanics
- Card purchasing and deck management
- Interactive graphical user interface
- Settings menu with independent music and sound controls
- Automated testing

## Screenshots

<table>
  <tr>
    <td align="center">
      <strong>Gameplay</strong><br>
      <img src="docs/screenshots/gameplay.png" alt="Gameplay view" width="480">
    </td>
    <td align="center">
      <strong>Card Market</strong><br>
      <img src="docs/screenshots/card-market.png" alt="Card market view" width="480">
    </td>
  </tr>
  <tr>
    <td align="center">
      <strong>Deck Overview</strong><br>
      <img src="docs/screenshots/deck-overview.png" alt="Deck overview" width="480">
    </td>
    <td align="center">
      <strong>Settings Menu</strong><br>
      <img src="docs/screenshots/settings-menu.png" alt="Settings menu" width="480">
    </td>
  </tr>
</table>

## Technologies

| Category | Technologies |
|---|---|
| Programming language | Kotlin |
| GUI framework | Board Game Workbench (BGW) |
| Testing | JUnit 5, Kotlin Test |
| Code coverage | JaCoCo |
| Static code analysis | Detekt |
| Build automation | Gradle |
| Version control | Git, GitLab |
| Development methodology | Agile development, Scrum |

## Architecture

The project follows a layered architecture:

- **Entity layer:** Game state, players, cards and other domain entities.
- **Service layer:** Game logic, movement validation and game actions.
- **GUI layer:** User interface, interaction and visual representation of the game state.

## My Contributions

As a member of the development team, I contributed to:

- Implementation of movement mechanics and special terrain interactions.
- Support for multiple independently movable figures per player.
- Highlighting playable cards to improve usability.
- Development of the deck overview interface.
- Implementation of the settings menu with independent volume and mute controls.
- Development of automated tests and participation in code reviews.

## Software Quality

Results for the portfolio snapshot:

| Metric | Result |
|---|---:|
| Automated tests passed | 547 / 547 |
| Automated GUI tests | 150 |
| Line coverage (evaluated classes) | 98.8% |
| Failed tests | 0 |

## Getting Started

### Requirements

- JDK 21 for running Gradle
- JDK 11 toolchain for the application
- Internet connection for the initial dependency download

The Gradle Wrapper manages the required Gradle distribution. Dependencies are resolved from public repositories.

### Build and Test

Windows:

    .\gradlew.bat clean build

Linux and macOS:

    sh ./gradlew clean build

### Run the Application

Windows:

    .\gradlew.bat run

Linux and macOS:

    sh ./gradlew run

### Generate Coverage Report

Windows:

    .\gradlew.bat jacocoTestReport

Linux and macOS:

    sh ./gradlew jacocoTestReport

Test, coverage and static analysis reports are available in `build/reports/`.

## Project Context

This project was developed collaboratively as part of the Software Engineering Practical Course (SoPra) at TU Dortmund University.

This repository represents a separate portfolio version of the ongoing university team project.

