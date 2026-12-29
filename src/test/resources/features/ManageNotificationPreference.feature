Feature: Manage Notification Preference
    In order to receive only the notifications I want, where I want them
    As a user
    I want to manage my own notification preferences

    Background:
        Given There is a registered user with email "user@sample.app" and password "password"
        And There is a registered user with email "another@sample.app" and password "password"
        And There is a registered admin with email "admin@sample.app" and password "password"
        And "user@sample.app" has the "REMINDER_24H" notifications by "EMAIL" enabled
        And "another@sample.app" has the "RETURN_NOTICE" notifications by "PUSH" enabled

    Scenario: The creator of a preference owns it
        Given I login as "user@sample.app" with password "password"
        When I set a preference to disable the "RETURN_NOTICE" notifications by "PUSH"
        Then The response code is 201
        And "user@sample.app" has a preference with "RETURN_NOTICE" by "PUSH" disabled

    Scenario: A preference cannot be created for another user
        Given I login as "user@sample.app" with password "password"
        When I set a preference to disable the "REMINDER_24H" notifications by "PUSH" for "another@sample.app"
        Then The response code is 201
        And "user@sample.app" has a preference with "REMINDER_24H" by "PUSH" disabled
        And "another@sample.app" has 1 notification preferences

    Scenario Outline: Cannot create a preference with an unknown type or channel
        Given I login as "user@sample.app" with password "password"
        When I set a preference to disable the "<type>" notifications by "<channel>"
        Then The response code is 400

        Examples:
            | type          | channel |
            | UNKNOWN       | EMAIL   |
            | RETURN_NOTICE | PIGEON  |

    Scenario: A user cannot have two preferences for the same type and channel
        Given I login as "user@sample.app" with password "password"
        When I set a preference to disable the "REMINDER_24H" notifications by "EMAIL"
        Then The response code is 409
        And "user@sample.app" has 1 notification preferences

    Scenario: Preferences cannot be created when not authenticated
        Given I'm not logged in
        When I set a preference to disable the "RETURN_NOTICE" notifications by "PUSH"
        Then The response code is 401

    Scenario Outline: Users list only their own preferences, admins list all
        Given I login as "<email>" with password "password"
        When I list the notification preferences
        Then The response code is 200
        And The notification preference list has <count> preferences

        Examples:
            | email            | count |
            | user@sample.app  | 1     |
            | admin@sample.app | 2     |

    Scenario: A user disables their own preference
        Given I login as "user@sample.app" with password "password"
        When I disable the notification preference of "user@sample.app"
        Then The response code is 200
        And "user@sample.app" has a preference with "REMINDER_24H" by "EMAIL" disabled

    Scenario: A user cannot access the preference of another user
        Given I login as "user@sample.app" with password "password"
        When I retrieve the notification preference of "another@sample.app"
        Then The response code is 404
        When I disable the notification preference of "another@sample.app"
        Then The response code is 404
        When I delete the notification preference of "another@sample.app"
        Then The response code is 404
        And "another@sample.app" has 1 notification preferences

    Scenario: A user deletes their own preference
        Given I login as "user@sample.app" with password "password"
        When I delete the notification preference of "user@sample.app"
        Then The response code is 204
        And "user@sample.app" has 0 notification preferences

    Scenario Outline: Mandatory notifications cannot be disabled
        Given I login as "user@sample.app" with password "password"
        When I set a preference to disable the "<type>" notifications by "EMAIL"
        Then The response code is 409
        And "user@sample.app" has 1 notification preferences

        Examples:
            | type              |
            | BOOKING_CONFIRMED |
            | BOOKING_CANCELLED |
            | DEPOSIT_RELEASED  |
            | DEPOSIT_RETAINED  |
            | INCIDENT_REPORTED |
            | INCIDENT_RESOLVED |
            | DRIVER_APPROVED   |
            | DRIVER_REJECTED   |
            | COMPANY_APPROVED  |
            | VEHICLE_REJECTED  |

    Scenario: An existing preference of a mandatory type cannot be disabled
        Given "admin@sample.app" has the "BOOKING_CONFIRMED" notifications by "EMAIL" enabled
        And I login as "admin@sample.app" with password "password"
        When I disable the notification preference of "admin@sample.app"
        Then The response code is 409
        And "admin@sample.app" has a preference with "BOOKING_CONFIRMED" by "EMAIL" enabled

    Scenario: A preference must state whether it is enabled
        Given I login as "user@sample.app" with password "password"
        When I set a preference for the "MARKETING" notifications by "EMAIL" without stating whether it is enabled
        Then The response code is 400
        And "user@sample.app" has 1 notification preferences

    # Effect of the preferences set through the API on what is sent

    Scenario: A disabled notification is not sent by that channel until it is enabled again
        Given I login as "user@sample.app" with password "password"
        When I disable the notification preference of "user@sample.app"
        And The system sends a "REMINDER_24H" notification to "user@sample.app" by "EMAIL, PUSH"
        Then "user@sample.app" has received "REMINDER_24H" by "PUSH"
        When I enable the notification preference of "user@sample.app"
        Then The response code is 200
        When The system sends a "REMINDER_24H" notification to "user@sample.app" by "EMAIL"
        Then "user@sample.app" has received "REMINDER_24H" by "EMAIL, PUSH"

    Scenario: MARKETING is not sent until the user enables it, and only by the chosen channel
        Given I login as "user@sample.app" with password "password"
        When The system sends a "MARKETING" notification to "user@sample.app" by "EMAIL, PUSH"
        Then "user@sample.app" has received "MARKETING" by ""
        When I set a preference to enable the "MARKETING" notifications by "PUSH"
        Then The response code is 201
        When The system sends a "MARKETING" notification to "user@sample.app" by "EMAIL, PUSH"
        Then "user@sample.app" has received "MARKETING" by "PUSH"

    Scenario: A mandatory notification is still sent after trying to disable it
        Given I login as "user@sample.app" with password "password"
        When I set a preference to disable the "BOOKING_CONFIRMED" notifications by "EMAIL"
        Then The response code is 409
        When The system sends a "BOOKING_CONFIRMED" notification to "user@sample.app" by "EMAIL, PUSH"
        Then "user@sample.app" has received "BOOKING_CONFIRMED" by "EMAIL, PUSH"
