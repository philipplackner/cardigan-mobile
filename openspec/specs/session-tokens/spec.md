# session-tokens Specification

## Purpose

Defines how the Android and iOS app keeps the tokens of a session: what is stored on the device, when tokens are refreshed, how requests share one refresh, and what happens when a token can't be saved or the session ends while requests run.

## Requirements

### Requirement: The stored session is encrypted
The app SHALL store the refresh token and the signed-in email encrypted, with a key held by the platform's secure key storage. It SHALL keep the access token in memory only. `api-auth-tokens` "Mobile uses the body transport" defines when a new refresh token is saved.

#### Scenario: After login
- **WHEN** a login succeeds
- **THEN** the refresh token and the email the backend returned are stored, and the access token is not

#### Scenario: After a refresh
- **WHEN** a refresh succeeds
- **THEN** the stored refresh token is the new one, the stored email is unchanged, and both were saved before any request was sent with the new access token

#### Scenario: Reading the store file
- **WHEN** a signed-in user's session has been refreshed at least once and the app's store file is read directly
- **THEN** it contains none of the access token, the refresh token and the email in plain text

### Requirement: The stored session stays on this device
The app SHALL keep the stored session out of device backups and device transfers.

#### Scenario: New device from a backup
- **WHEN** the user sets up a new device from a backup of the old one and opens the app
- **THEN** the login screen shows without a banner

### Requirement: A reinstalled app starts signed out
After the app was deleted and installed again, it SHALL start without a session on both platforms.

#### Scenario: Reinstall on iOS
- **WHEN** a signed-in user deletes the iOS app, installs it again and opens it
- **THEN** the login screen shows without a banner

#### Scenario: Reinstall on Android
- **WHEN** a signed-in user's Android app was backed up, is deleted and is installed again, and the system restores the backup
- **THEN** the login screen shows without a banner

### Requirement: A login that can't be saved fails
When the session of a successful login or register can't be saved, the app SHALL stay signed out, SHALL keep nothing of that session, and SHALL ask the server to end it. The screen SHALL show the banner of `auth-screens` "Connection and unexpected errors".

#### Scenario: Save fails on login
- **WHEN** the backend accepts a login and saving the session fails
- **THEN** the login screen shows "Couldn't reach Cardigan. Check your connection and try again.", the user is signed out, and one logout request with the new refresh token is sent

#### Scenario: Save fails on register
- **WHEN** the backend accepts a register and saving the session fails
- **THEN** the Register screen shows the same banner and the user is signed out

### Requirement: A refreshed token that can't be saved ends the session
When the new refresh token of a refresh can't be saved, the app SHALL end the session as `session-lifecycle` "Session ending on its own" describes, SHALL NOT send a request with the new access token, and SHALL ask the server to end the session. This also applies to the refresh at app start: the login screen SHALL open with the session expired banner, and `session-lifecycle` "Restore failure that isn't a rejection" does not apply.

#### Scenario: Save fails on refresh
- **WHEN** a refresh succeeds and saving the new refresh token fails
- **THEN** the login screen shows with the session expired banner, the waiting request is not retried, and one logout request with the new refresh token is sent

#### Scenario: Save fails at app start
- **WHEN** the refresh at app start succeeds and saving the new refresh token fails
- **THEN** the login screen is the first screen shown, with the session expired banner, and nothing is stored

### Requirement: Tokens are refreshed only after a 401 or at app start
The app SHALL refresh only when a protected request is answered with 401 or when it restores a session at app start. It SHALL NOT refresh because of `accessTokenExpiresAt`. Requests to the public auth endpoints SHALL carry no access token and SHALL NOT cause a refresh.

#### Scenario: Expiry time has passed
- **WHEN** the access token's `accessTokenExpiresAt` is in the past and the backend still accepts the token
- **THEN** the request succeeds and no refresh is sent

#### Scenario: Wrong password
- **WHEN** the app holds a session and a login request is answered with 401 `INVALID_CREDENTIALS`
- **THEN** the login request carried no access token, no refresh is sent, and the held session is unchanged

#### Scenario: First request after an offline start
- **WHEN** the restore at app start couldn't reach the backend and a protected request is then answered with 401
- **THEN** the app refreshes with the stored refresh token and retries the request

### Requirement: Waiting requests share one refresh and its result
Every request that is answered with 401 while a refresh runs, or that was sent with an access token an earlier refresh already replaced, SHALL use that refresh instead of starting another. A failure that isn't a rejection SHALL be reported to every waiting request with the refresh's own status category.

#### Scenario: Shared failure
- **WHEN** three requests are answered with 401, and the one refresh they wait for fails without a connection
- **THEN** one refresh request was sent, all three requests fail with the no-connection category, and the session is kept

#### Scenario: Late 401
- **WHEN** a request sent with the old access token is answered with 401 after a refresh has already finished
- **THEN** it is retried with the new access token and no second refresh is sent

#### Scenario: Old 401 during a newer refresh
- **WHEN** a request sent with an access token from before the last refresh is answered with 401 while the next refresh is running
- **THEN** it waits for the running refresh and is retried once with the newest access token, and the session is kept

#### Scenario: Later request after a failure
- **WHEN** a refresh failed with a 5xx and a later request is answered with 401
- **THEN** a new refresh is sent

### Requirement: A late second 401 keeps a renewed session
When a retried request is answered with 401 again while a newer refresh runs, or after a newer refresh has replaced the access token the retry carried, only that request SHALL fail. The app SHALL keep the session and SHALL NOT send the request again. Every other second 401 SHALL end the session, as `api-auth-tokens` "Clients end the session on a rejected refresh" describes.

#### Scenario: Retry's token was replaced
- **WHEN** a retried request is answered with 401 after another request's refresh has replaced the access token it carried
- **THEN** that request fails with the 401, it is not sent again, the user stays signed in, and the next request uses the newest access token

#### Scenario: Newer refresh still running
- **WHEN** a retried request is answered with 401 while another request's refresh is running, and that refresh then succeeds
- **THEN** the retried request fails with the 401, it is not sent again, and the user stays signed in

### Requirement: Leaving a screen doesn't stop a refresh
A running refresh SHALL finish and its new refresh token SHALL be saved even when the request that caused it is cancelled.

#### Scenario: Request cancelled during the refresh
- **WHEN** the user leaves the screen whose request started a refresh before the refresh is answered
- **THEN** the new refresh token is saved, and the next request uses the new access token without another refresh

### Requirement: An ended session leaves nothing behind
The app SHALL throw away the result of a refresh that finishes after its session ended. A request sent during an earlier session SHALL NOT be retried in a later one, and its 401 SHALL NOT end the later session. Once the app has started to end a session, it SHALL finish clearing it and show the login screen, even when the screen or request that caused it is gone. When the stored session can't be cleared, the app SHALL delete the store's file instead.

#### Scenario: Logout during a refresh
- **WHEN** the user logs out while a refresh runs and the refresh then succeeds
- **THEN** nothing is stored and the login screen stays, without a banner

#### Scenario: Next user logs in
- **WHEN** a request of user A is answered with 401 after A logged out and B logged in
- **THEN** the request fails, it is not sent again with B's access token, and B stays signed in

#### Scenario: App left during the logout
- **WHEN** the user logs out and leaves the app before the stored session is deleted
- **THEN** the stored session is still deleted, one logout request is sent, and the next start shows the login screen without a banner

#### Scenario: Screen left while the session ends
- **WHEN** a retried request gets a second 401 and the user leaves its screen before the stored session is cleared
- **THEN** the stored session is removed and the login screen shows with the session expired banner

#### Scenario: Stored session can't be cleared
- **WHEN** the user logs out and clearing the store fails, for example on a full disk
- **THEN** the store's file is deleted, and the next start shows the login screen without a banner

### Requirement: The server is told about a logout once
On logout the app SHALL send one logout request with the session's refresh token after it has cleared the session on the device. It SHALL ignore the result and SHALL NOT send the request again.

#### Scenario: Device first
- **WHEN** the user logs out
- **THEN** one logout request with the session's refresh token is sent, and the stored session is already gone when it is sent

#### Scenario: Logout request fails
- **WHEN** the logout request is answered with a 5xx or can't reach the backend
- **THEN** the user stays on the login screen without a message, and no second logout request is sent in the next 10 minutes or at the next app start
