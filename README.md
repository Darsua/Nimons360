# Nimons360

> This repository contains only the Android client for Nimons360. The backend services are maintained in a [Labpro's repository](https://github.com/Labpro-22/if3210-backend-2026), while the livestreaming infrastructure (LiveKit) is self hosted [this repository](https://github.com/l0stplains/nimons360-livekit-infra)

<p align="center">
  <img width="1280" src="/docs/banner.png" alt="Nimons360 Banner">
</p>

<p align="center">
<a href="https://github.com/Labpro-22/ms1-k01-ctf/releases">Releases [Download APK]</a>
  ·
<a href="/openapi.yml">OpenAPI Specs</a>
    ·
<a href="/docs">Project Specification (Bahasa Indonesia)</a>
</p>

---

## Table of Contents <a name="table-of-contents"></a>

* [The Team](#the-team)
* [About](#about)
* [Tech Stack](#tech-stack)
* [Application Features](#features)
* [Screenshots](#screenshots)
* [OWASP Mobile Security Analysis](#owasp-mobile-security-analysis)
* [How to Run](#how-to-run)
* [Task Distribution](#task-distribution)
* [Work Hours](#work-hours)

---

## The Team <a name="the-team"></a>

<div align="right">(<a href="#table-of-contents">back to top</a>)</div>  

**PT Cianjur Tech Fund Tbk (CTF)**

<table>
  <tr align="left">
    <td><b>NIM</b></td>
    <td><b>Name</b></td>
    <td align="center"><b>GitHub</b></td>
  </tr>
  <tr align="left">
    <td>13523002</td>
    <td>Refki Alfarizi</td>
    <td align="center" >
      <div style="margin-right: 20px;">
      <a href="https://github.com/l0stplains" ><img src="https://github.com/l0stplains.png" width="48px;" alt=""/> <br/> <sub><b> @l0stplains </b></sub></a><br/>
      </div>
    </td>
  </tr>
  <tr align="left">
    <td>13523004</td>
    <td>Razi Rachman Widyadhana</td>
    <td align="center" >
      <div style="margin-right: 20px;">
      <a href="https://github.com/zirachw" ><img src="https://github.com/zirachw.png" width="48px;" alt=""/> <br/> <sub><b> @zirachw </b></sub></a><br/>
      </div>
    </td>
  </tr>
  <tr align="left">
    <td>13523061</td>
    <td>Darrel Adinarya Sunanda</td>
    <td align="center" >
      <div style="margin-right: 20px;">
      <a href="https://github.com/Darsua" ><img src="https://github.com/Darsua.png" width="48px;" alt=""/> <br/> <sub><b> @Darsua </b></sub></a><br/>
      </div>
    </td>
  </tr>
</table>

---

## About <a name="about"></a>

<div align="right">(<a href="#table-of-contents">back to top</a>)</div>  

<p align="justify">This repository is the <b>first capstone project</b> for the IF3210 Mobile App Development (2026) at <a href="https://itb.ac.id" target="_blank">Institut Teknologi Bandung</a>.</p>
<p align="justify"><b>Nimons360</b> (inspired by <a href="https://intl.life360.com/" target="_blank">Life360</a>) is a real-time, mobile-first family safety application. Users can create or join family groups, share invite codes, deep links, or QR codes, and see member positions on an interactive map. As family members move, their locations update through WebSockets, while the application also displays battery level, charging state, smartphone orientation, profile image, and active network connection status.</p>

<p align="justify">The client goes beyond live tracking with marked locations, background location sharing, Firebase Cloud Messaging, profile photo upload, responsive portrait and landscape layouts, Instagram Story sharing from the map, analytics for movement history, customizable map pins, and LiveKit livestreaming for real-time visual context. Marked locations can store names, descriptions, and photos, then be edited, deleted, previewed, or opened in Google Maps.</p>

---

## Tech Stack <a name="tech-stack"></a>

<div align="right">(<a href="#table-of-contents">back to top</a>)</div>  

This project is a native Android application built with Kotlin and structured around the MVVM pattern. The interface uses a hybrid approach, combining Jetpack Compose with traditional XML layouts. Real-time location tracking is handled via bi-directional WebSockets rather than standard HTTP polling. For offline resilience and security, the app caches essential data locally using Room and stores sensitive payloads like JWTs in encrypted preferences.

### Libraries Used

| Library | Description |
| :--- | :--- |
| **Jetpack Compose & Material 3** | Modern, declarative UI toolkit used for building responsive and beautiful native Android interfaces. |
| **AndroidX Navigation** | Handles in-app routing, transitions, and passing safe arguments between screens/fragments. |
| **Hilt (Dagger)** | Dependency injection framework to simplify architecture and manage application-wide dependencies. |
| **Room** | SQLite abstraction layer for robust local database storage, used to save offline data like pinned families and favorite locations. |
| **Retrofit & OkHttp** | Type-safe HTTP client and network interceptors for executing REST API requests and handling WebSockets. |
| **Moshi** | Modern JSON serialization/deserialization library for Kotlin to easily parse API payloads. |
| **Kotlin Coroutines** | Asynchronous programming design pattern for smoothly handling background tasks, network calls, and data streams. |
| **Osmdroid** | Open-source mapping library to render the interactive live-tracking map without relying on paid map services. |
| **Play Services Location** | Google's API to accurately fetch the user's real-time GPS coordinates for map positioning. |
| **LiveKit** | Real-time WebRTC SDK utilized to power the bonus real-time video livestreaming feature. |
| **Coil & Glide** | Fast, lightweight image loading libraries optimized for fetching and caching images like user avatars and family icons. |
| **Firebase Cloud Messaging** | Push notification service used for family broadcasts, member greetings, and foreground notification display. |
| **ZXing & UCrop** | ZXing generates family invite QR codes, while UCrop supports profile and location photo cropping before upload or local storage. |
| **DataStore & Security Crypto** | Modern preference storage paired with EncryptedSharedPreferences to securely store sensitive data, such as JWT authentication tokens. |
| **SwipeRefreshLayout** | Native Android UI component providing the standard pull-to-refresh functionality for lists and feeds. |

---

## Application Features <a name="features"></a>

<div align="right">(<a href="#table-of-contents">back to top</a>)</div>  

### Authentication & Profile Management
The application requires login before any feature is accessible. JWT tokens are stored in EncryptedSharedPreferences, expired sessions redirect users back to Login, and logout clears the authenticated navigation state. Profile management supports display-name editing, profile photo upload from camera or gallery, notification preferences, location-sharing preferences, analytics access, and custom pin personalization.

### Family Discovery & Management
Users can discover random families, view joined families, create new families with custom icons, join existing families through 6-character invite codes, and leave families with confirmation. Pinned families are stored locally with Room, while family search keeps long lists manageable. Family invitations can be shared as plain links or branded QR codes, and recipients can open the shared invite directly in the app.

### Live Interactive Map & Tracking
The map is powered by `osmdroid` and updates member positions through WebSockets. Presence payloads include GPS coordinates, phone heading, battery level, charging state, network type, and profile image. The current user's marker follows orientation changes, stale members are removed when updates stop, and the map keeps its camera position across navigation. Background location sharing runs through a foreground service so the user's latest position can continue updating after the app leaves the foreground.

### Extended Map Locations
Favorite locations support a full marking workflow. A long press opens a Mark Location bottom sheet with coordinates, name, description, optional photos, current-location selection, and local photo storage. Saved locations appear as star markers, can be opened from the map, edited, deleted, previewed with pinch-to-zoom photos, and opened in Google Maps for navigation.

### Notifications & Greetings
Firebase Cloud Messaging handles family broadcasts and member greetings. Users can send a message to an entire family, send a targeted greeting to a family member, or use the time-based quick greeting card for Good Morning, Good Afternoon, and Good Night messages. Notifications are displayed in foreground, background, and terminated app states, while a Profile toggle subscribes or unsubscribes the user from notification delivery.

### Real-Time Livestreaming
Sometimes a map isn't enough. Powered by the LiveKit Android SDK, family members can start a live video broadcast to share their immediate surroundings with the rest of their group instantly, providing crucial visual context in unfamiliar environments or emergencies.

### Responsive UI
Key screens support portrait and landscape layouts, including expanded bottom sheets, adjusted map controls, and wider layouts for family details and map interactions.

### Sharing
Family invites can be shared as links or QR codes. The map can also capture the current visible map surface with PixelCopy and share it to Instagram Story through the native Instagram intent.

### Analytics
Analytics summarizes movement history through distance totals, average movement, daily history, and exportable location data.

### Custom Pins
Custom pins let users download pin assets with foreground progress feedback, select a downloaded pin, and persist a personalized marker for the current user's map presence.

### API Documentation
The root `openapi.yml` documents the REST API used by the Android client. M2 extends the specification with profile photo upload and notification endpoints for subscribing, unsubscribing, sending family broadcasts, and sending member greetings.

### Global Network Sensing
Stay informed about your connection stability. The application features a real-time global pop-up detection system that alerts you the moment your device loses internet connectivity, ensuring you are never caught off guard.

---

## Screenshots <a name="screenshots"></a>

<div align="right">(<a href="#table-of-contents">back to top</a>)</div>  

The Milestone 1 screenshots use the filenames already present in `/screenshots`. The Milestone 2 tables use placeholder filenames that follow the same lowercase hyphenated style. Once the matching image files are pushed into `/screenshots`, GitHub will render them automatically.

### Milestone 1 Screenshots

#### Authentication & Profile
| Login | Profile View | Profile Edit |
| :---: | :---: | :---: |
| <img src="/screenshots/login.png" width="250px"> | <img src="/screenshots/profile-view.png" width="250px"> | <img src="/screenshots/profile-edit.png" width="250px"> |

#### Dashboard & Family Organization
| Home Dashboard | Discover Families | My Families |
| :---: | :---: | :---: |
| <img src="/screenshots/home.png" width="250px"> | <img src="/screenshots/families-all.png" width="250px"> | <img src="/screenshots/families-my.png" width="250px"> |
| **Search Families** | **Create Family** | **Join Family** |
| <img src="/screenshots/families-search.png" width="250px"> | <img src="/screenshots/family-create.png" width="250px"> | <img src="/screenshots/family-join.png" width="250px"> |
| **Family Details (Open)** | **Family Details (Close)** | |
| <img src="/screenshots/family-detail-open.png" width="250px"> | <img src="/screenshots/family-detail-close.png" width="250px"> | |

#### Live Tracking & Maps
| Map View | Map User Info | Map Own Info |
| :---: | :---: | :---: |
| <img src="/screenshots/map-view.png" width="250px"> | <img src="/screenshots/map-user-info.png" width="250px"> | <img src="/screenshots/map-own-info.png" width="250px"> |
| **Map Fav Info** | **Map Fav Location** | **Map Filter** |
| <img src="/screenshots/map-fav-info.png" width="250px"> | <img src="/screenshots/map-fav-location.png" width="250px"> | <img src="/screenshots/map-filter.png" width="250px"> |
| **Map Search** | **Map GPS Off** | **Map GPS Pause** |
| <img src="/screenshots/map-search.png" width="250px"> | <img src="/screenshots/map-gps-off.png" width="250px"> | <img src="/screenshots/map-gps-pause.png" width="250px"> |

#### Network
| Network Sensing |
| :---: |
| <img src="/screenshots/internet-off.png" width="250px"> |

#### Real-Time Livestreaming
| Broadcasting Stream | Viewer Stream |
| :---: | :---: |
| <img src="/screenshots/live-broadcaster.png" width="250px"> | <img src="/screenshots/live-viewer.png" width="250px"> |

### Milestone 2 Screenshots

#### Extended Map Locations
| Mark Location | Location Detail |
| :---: | :---: |
| <img src="/screenshots/map-mark-location.png" width="250px"> | <img src="/screenshots/map-location-detail.png" width="250px"> |
| **Edit Location** | **Photo Preview** |
| <img src="/screenshots/map-location-edit.png" width="250px"> | <img src="/screenshots/map-location-photo-preview.png" width="250px"> |

#### Notifications & Greetings
| Family Broadcast | Member Greeting | Notification Preference |
| :---: | :---: | :---: |
| <img src="/screenshots/broadcast-family.jpeg" width="250px"> | <img src="/screenshots/broadcast-greeting.jpeg" width="250px"> | <img src="/screenshots/notification-preference.png" width="250px"> |
| **Foreground Notification** | **Quick Greeting Card** | **Map Greeting Sheet** |
| <img src="/screenshots/notification+foreground.jpeg" width="250px"> | <img src="/screenshots/notification-quick-greeting.png" width="250px"> | <img src="/screenshots/broadcast-map-greeting.jpeg" width="250px"> |

#### Profile & Family Sharing
| Profile View (New) | Profile Photo Upload | Share Family Link | Share Family QR |
| :---: | :---: | :---: | :---: |
| <img src="/screenshots/profil-view-new.jpeg" width="250px"> | <img src="/screenshots/profile-photo-upload.png" width="250px"> | <img src="/screenshots/family-share-link.png" width="250px"> | <img src="/screenshots/family-share-qr.png" width="250px"> |

#### Responsive
| Login Landscape | Home Landscape | Families Landscape |
| :---: | :---: | :---: |
| <img src="/screenshots/login-landscape.png" width="250px"> | <img src="/screenshots/home-landscape.png" width="250px"> | <img src="/screenshots/families-landscape.png" width="250px"> |
| **Create Family Landscape** | **Profile Landscape** | **Analytics Landscape** |
| <img src="/screenshots/family-create-landscape.png" width="250px"> | <img src="/screenshots/profile-landscape.png" width="250px"> | <img src="/screenshots/analytics-overview-landscape.png" width="250px"> |
| **Customize Pin Landscape** | **Map Landscape** | **Family Detail Landscape** |
| <img src="/screenshots/custom-pin-list-landscape.png" width="250px"> | <img src="/screenshots/map-landscape.png" width="250px"> | <img src="/screenshots/family-detail-landscape.png" width="250px"> |

#### Story Sharing
| Share Story Confirmation | Instagram Story Composer |
| :---: | :---: |
| <img src="/screenshots/map-share-story-confirm.png" width="250px"> | <img src="/screenshots/map-share-instagram-story.png" width="250px"> |

#### Analytics
| Analytics Overview | Analytics Distance Chart | Analytics CSV Export |
| :---: | :---: | :---: |
| <img src="/screenshots/analytics-overview.png" width="250px"> | <img src="/screenshots/analytics-distance-chart.png" width="250px"> | <img src="/screenshots/analytics-csv-export.png" width="250px"> |

#### Custom Pins
| Customize Pin | Pin Download Progress | Selected Custom Pin |
| :---: | :---: | :---: |
| <img src="/screenshots/custom-pin-list.png" width="250px"> | <img src="/screenshots/custom-pin-download-progress.png" width="250px"> | <img src="/screenshots/custom-pin-selected-map.png" width="250px"> |

---

## OWASP Mobile Security Analysis <a name="owasp-mobile-security-analysis"></a>

<div align="right">(<a href="#table-of-contents">back to top</a>)</div>

This section documents the implementation and analysis of mobile security practices in Nimons360 based on **OWASP Top 10 Mobile 2024**. The analysis focuses on **M4: Insufficient Input/Output Validation**, **M8: Security Misconfiguration**, and **M9: Insecure Data Storage**.

### Implemented Security Practices

From the OWASP-related security practices required in the specification, Nimons360 implements the following:

| Security Practice | Implementation |
| :--- | :--- |
| **Input validation** | The app validates important user inputs such as login fields, family creation form, family join code, favorite-location coordinates, and livestream comments. |
| **Secure sensitive data storage** | Authentication tokens are stored using `EncryptedSharedPreferences`, so JWT tokens are encrypted at rest instead of being stored as plain text. |
| **Secure connection** | The app communicates with backend services using HTTPS for REST API requests and WSS for real-time WebSocket tracking. |
| **Safe error handling** | Several network and session errors are handled using controlled UI messages, without directly exposing sensitive internal details to users. |

Based on these implementations, Nimons360 satisfies the required minimum of two security practices. In practice, the app implements more than two, especially secure token storage, secure network communication, input validation, and safer error handling.

---

### M4: Insufficient Input/Output Validation

Nimons360 applies validation in several important client-side flows. Login fields are checked before submission, family names are trimmed and limited, join codes must follow the expected format, favorite-location coordinates are validated using valid latitude and longitude ranges, and livestream comments have length restrictions.

These validations help prevent invalid or malformed input from being processed by the application UI and reduce the risk of unexpected behavior in client-side features.

**Risk level:** Low

---

### M8: Security Misconfiguration

Nimons360 uses secure communication channels by default. REST API requests are sent through HTTPS, while real-time tracking uses WSS. Authorization headers are also redacted from HTTP logs, and detailed HTTP body logging is limited to debug builds.

The app also uses Android component configuration carefully, such as limiting unnecessary exposure of internal components and using modern Android SDK behavior that restricts unsafe cleartext traffic.

**Risk level:** Low

---

### M9: Insecure Data Storage

Nimons360 protects sensitive authentication data by storing JWT tokens using encrypted preferences. Passwords are not stored locally, and tokens are cleared during sign-out or when the session becomes invalid.

The encrypted token storage is also excluded from backup, reducing the risk of sensitive authentication data being restored or copied unintentionally.

**Risk level:** Low

---

### Summary

| OWASP Category | Assessment | Risk |
| :--- | :--- | :--- |
| **M4: Input/Output Validation** | Important form and map-related inputs are validated on the client side. | Low |
| **M8: Security Misconfiguration** | HTTPS/WSS, log redaction, and safer Android configuration are applied. | Low |
| **M9: Insecure Data Storage** | Authentication tokens are encrypted and not stored as plain text. | Low |

Overall, Nimons360 has implemented the required OWASP-related security practices for the assignment scope. The app applies input validation, protects authentication tokens, uses secure network connections, and handles several errors without exposing sensitive technical details.

---

## How to Run <a name="how-to-run"></a>

<div align="right">(<a href="#table-of-contents">back to top</a>)</div>  

### Prerequisites
* Android Studio (Koala or newer recommended)
* Minimum SDK: Android 11 (API Level 30)
* Target SDK: Android 15 (API Level 35)
  
> [!WARNING]  
> This application was primarily developed and tested on Android 15 (API Level 35). While core functionalities are fully supported down to Android 11 (API Level 30), you may experience minor UI inconsistencies or layout variations on older operating systems.

### Setup & Build
1. Clone this repository.
2. If utilizing the LiveKit Livestreaming feature, ensure your `livekit.tokens.baseUrl` property is set in your `local.properties` or gradle configuration.
3. Sync Gradle and run the app on a physical device (Emulators may struggle with WebSockets, Location Services, and Camera hardware).

### Local Backend (Optional)
If the provided Labpro server is down, you can host the backend locally using [this repository](https://github.com/Labpro-22/if3210-backend-2026). Adjust the base URL in your Retrofit/WebSocket configuration to point to your local machine.

## Task Distribution <a name="task-distribution"></a>

<div align="right">(<a href="#table-of-contents">back to top</a>)</div>  

| NIM | Name | Milestone 1 Focus | Milestone 2 Focus |
| :--- | :--- | :--- | :--- |
| 13523002 | Refki Alfarizi | Authentication, Profile Management, Home Dashboard, Create Family, Family Details, Real-Time Livestreaming, LiveKit Infrastructure, Design | Profile photo upload, family share deep link, family share QR code, customizable pin, Responsive Layout (All) |
| 13523004 | Razi Rachman Widyadhana | Live Interactive Map & Tracking, Orientation Sensor, User Pin Info, Favorite Locations, Search & Filter in Map, GPS Status Banner | Extended map locations, responsive map behavior, background location sharing, Instagram Story sharing |
| 13523061 | Darrel Adinarya Sunanda | Discover & Search Families, Families Menu, Local Pinning, Network Sensing Dialog, OpenAPI Specifications | FCM notifications, broadcast messages, member greetings, notification preference, analytics, OpenAPI M2 update |

---

## Work Hours <a name="work-hours"></a>

<div align="right">(<a href="#table-of-contents">back to top</a>)</div>  

| NIM | Name | M1 Preparation (Hours) | M1 Work (Hours) | M2 Preparation (Hours) | M2 Work (Hours) |
| :--- | :--- | :---: | :---: | :---: | :---: |
| 13523002 | Refki Alfarizi | 14 | 54 | 16 | 58 |
| 13523004 | Razi Rachman Widyadhana | 8 | 30 | 8 | 51 |
| 13523061 | Darrel Adinarya Sunanda | 6 | 26 | 6 | 43 |
---

<p align="center">
   <em><strong>© 2026 PT Cianjur Tech Fund Tbk (CTF).</strong></em>
</p>
