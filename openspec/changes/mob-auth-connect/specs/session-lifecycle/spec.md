# Spec Delta

## ADDED Requirements

### Requirement: Unreadable stored session at start
When a session is stored but can't be read at app start, the app SHALL delete it and open the login screen with the session expired banner. When the whole store is damaged, so that the app can't tell whether a session was stored, the login screen SHALL open without a banner.

#### Scenario: Key lost
- **WHEN** the app starts with a stored session it can't decrypt
- **THEN** the login screen shows "Your session has expired. Log in again to continue.", and no refresh request is sent

#### Scenario: Next start
- **WHEN** the app is started again after that, without a login in between
- **THEN** the login screen shows without a banner

#### Scenario: Whole store damaged
- **WHEN** the app starts and neither the stored session nor the record that one exists can be read
- **THEN** the login screen shows without a banner, and no refresh request is sent

### Requirement: Splash on a slow connection
While the restore at app start waits for the backend, the splash SHALL stay until the answer arrives or the request times out (`api-client` "Requests time out the same on both platforms"). A timeout SHALL count as a restore failure that isn't a rejection.

#### Scenario: Backend doesn't answer
- **WHEN** the app starts with a stored session and the refresh gets no answer within 30 seconds
- **THEN** the splash stays until the timeout, and then the board list opens with the session kept

#### Scenario: App reopened during the splash
- **WHEN** the user leaves the app with back while the splash shows and opens it again before the refresh is answered
- **THEN** the splash shows until that same refresh is answered, only one refresh request is sent, and then the board list opens
