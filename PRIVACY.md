# Driven privacy policy

_Last updated: December 23, 2026_

Driven is a drive log for Android. It records your drives, fill-ups and cars so you can see how far you drive, what you spend on fuel and your real fuel economy. This policy explains what the app collects, where it goes, and the choices you have.

## The short version

- There is no account, no sign-in and no Driven server. Your drives, routes, fill-ups and cars are stored only on your phone.
- Driven doesn't show ads, doesn't use analytics or tracking tools, and never sells or shares your data for advertising.
- A few features look things up on free OpenStreetMap services. These lookups send only the location being looked up, never your drive history.

## What Driven collects on your phone

- **Location**, including precise location. While a drive is being recorded, Driven uses GPS to save its route, distance, speed and duration. With your permission ("Allow all the time"), Driven collects location data to record drives automatically **even when the app is closed or not in use**. GPS only runs while you're driving: physical activity detection, and optionally your car's Bluetooth connection, tell the app when a drive starts so GPS can stay off the rest of the time.
- **Physical activity** (Android's activity recognition), used only to notice when you get into a vehicle.
- **Nearby devices** (Bluetooth), optional, used only to notice when your phone connects to or disconnects from your car's Bluetooth. Driven doesn't scan for other devices.
- **Things you enter**: car names and details, fill-ups (litres, price, station), maintenance, places you name, manual trips, and racing runs.
- **Motion sensor data** during a Racing session only, to time runs and laps. It isn't recorded at any other time.

All of this stays in the app's private storage on your phone.

## What leaves your phone

Driven contacts these services over an encrypted (HTTPS) connection. None of them receive your name, an account or an advertising ID. Like any web request, they see your phone's IP address.

| Feature | Service | What is sent | When |
| --- | --- | --- | --- |
| Gas station spotting | [Photon](https://photon.komoot.io) by komoot | The locations where a drive stopped | Once at the end of a drive. Turn off with "Spot gas station stops" in Settings. |
| Place names on the Places page | Photon by komoot | The location of a place you visit often | Once per place. Turn off with "Show addresses" on the Places page. |
| Searching for a place when adding a trip | Photon by komoot | The text you type, and your approximate area to rank results | When you search |
| Road distance for a trip you add by hand | [FOSSGIS routing](https://routing.openstreetmap.de) | The start and end of the trip | When you add the trip |
| Maps on drive pages | [OpenFreeMap](https://openfreemap.org) | Which map area is on screen (map tiles), not your route | When a map is shown |

Each service handles requests under its own privacy policy, for example [komoot's](https://www.komoot.com/privacy) and [OpenFreeMap's](https://openfreemap.org/privacy/).

## Backups and exports

- If you choose **Export & backup** in Settings, Driven writes a file (CSV, PDF or a backup file) to the place you pick. What happens to that file afterwards is up to you.
- Android's own backup to your Google account may include the app's data, if you have Android backup turned on. That backup is handled by Google under your Google account, not by Driven.

## Your choices

- You can refuse or remove any permission in Android settings. Without location, drives can't be recorded. Without "Allow all the time", drives only record while the app is open or when you start one yourself.
- You can turn off automatic drive detection, gas station spotting and place addresses in the app.
- You can delete any drive or fill-up in the app. Uninstalling the app, or clearing its storage, deletes all of its data from your phone.

## Children

Driven is meant for drivers and isn't directed at children.

## Changes

If this policy changes, the new version will be posted here with a new date.

## Contact

Questions about this policy: open an issue at https://github.com/dannylombardo/GPS_Tracker/issues or use the developer email on Driven's Google Play page.
