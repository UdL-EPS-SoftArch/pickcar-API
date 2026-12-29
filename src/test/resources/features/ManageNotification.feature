Feature: Manage Notification
    In order to keep up with my bookings, vehicles and documents
    As a user
    I want to see only my own notifications and mark them as read

    Background:
        Given There is a registered user with email "user@sample.app" and password "password"
        And There is a registered user with email "another@sample.app" and password "password"
        And There is a registered admin with email "admin@sample.app" and password "password"
        And There is a "BOOKING_CONFIRMED" notification titled "Booking confirmed" for "user@sample.app"
        And There is a "DRIVER_APPROVED" notification titled "Profile approved" for "another@sample.app"

    Scenario: An admin creates a notification for a user
        Given I login as "admin@sample.app" with password "password"
        When I create a "DEPOSIT_RELEASED" notification titled "Deposit released" by "PUSH" for "user@sample.app"
        Then The response code is 201
        And The new notification is an unread "DEPOSIT_RELEASED" by "PUSH" for "user@sample.app"

    Scenario Outline: Cannot create a notification with invalid attributes
        Given I login as "admin@sample.app" with password "password"
        When I create a "<type>" notification titled "<title>" by "<channel>" for "user@sample.app"
        Then The response code is 400

        Examples:
            | type              | title   | channel |
            | BOOKING_CONFIRMED |         | EMAIL   |
            | UNKNOWN           | Welcome | EMAIL   |
            | BOOKING_CONFIRMED | Welcome | PIGEON  |

    Scenario: A user cannot create notifications
        Given I login as "user@sample.app" with password "password"
        When I create a "DEPOSIT_RELEASED" notification titled "Forged" by "EMAIL" for "user@sample.app"
        Then The response code is 403
        And There is no notification titled "Forged"

    Scenario: Users list only their own notifications
        Given I login as "user@sample.app" with password "password"
        When I list the notifications
        Then The response code is 200
        And The notification list has only the titles "Booking confirmed"

    Scenario: An admin lists all the notifications
        Given I login as "admin@sample.app" with password "password"
        When I list the notifications
        Then The response code is 200
        And The notification list has only the titles "Booking confirmed, Profile approved"

    Scenario: Notifications are listed most recent first
        Given There is a "REMINDER_24H" notification titled "Reminder" for "user@sample.app"
        And There is a "RETURN_NOTICE" notification titled "Return" for "user@sample.app"
        And I login as "user@sample.app" with password "password"
        When I list the notifications
        Then The response code is 200
        And The notification list has in this order the titles "Return, Reminder, Booking confirmed"

    # Every event is stored once per channel, so the unread ones are counted by channel

    Scenario: The unread notifications of a channel are counted until they are read
        Given The system sends a "REMINDER_24H" notification to "user@sample.app" by "EMAIL, PUSH"
        And The system sends a "RETURN_NOTICE" notification to "user@sample.app" by "EMAIL"
        And I login as "user@sample.app" with password "password"
        When I list my unread notifications by "EMAIL"
        Then The response code is 200
        And The unread count is 3
        And The notification list has in this order the titles "Time to return the vehicle, Your booking starts soon, Booking confirmed"
        When I mark as read the notification titled "Time to return the vehicle"
        And I list my unread notifications by "EMAIL"
        Then The unread count is 2
        And The notification list has in this order the titles "Your booking starts soon, Booking confirmed"
        When I list my unread notifications by "PUSH"
        Then The unread count is 1

    Scenario Outline: The unread count has only the own notifications, also for an admin
        Given I login as "<email>" with password "password"
        When I list my unread notifications by "EMAIL"
        Then The response code is 200
        And The unread count is <count>

        Examples:
            | email              | count |
            | another@sample.app | 1     |
            | admin@sample.app   | 0     |

    Scenario: The unread notifications of an unknown channel cannot be listed
        Given I login as "user@sample.app" with password "password"
        When I list my unread notifications by "PIGEON"
        Then The response code is 400

    Scenario: The unread notifications are not available when not authenticated
        Given I'm not logged in
        When I list my unread notifications by "EMAIL"
        Then The response code is 401

    Scenario: Notifications are not available when not authenticated
        Given I'm not logged in
        When I list the notifications
        Then The response code is 401

    Scenario Outline: Only the recipient can retrieve a notification
        Given I login as "<email>" with password "password"
        When I retrieve the notification titled "Booking confirmed"
        Then The response code is <code>

        Examples:
            | email              | code |
            | user@sample.app    | 200  |
            | another@sample.app | 404  |

    Scenario: A user marks their notification as read
        Given I login as "user@sample.app" with password "password"
        When I mark as read the notification titled "Booking confirmed"
        Then The response code is 200
        And The notification titled "Booking confirmed" is read

    Scenario: A user cannot mark as read the notification of another user
        Given I login as "another@sample.app" with password "password"
        When I mark as read the notification titled "Booking confirmed"
        Then The response code is 404
        And The notification titled "Booking confirmed" is unread

    Scenario Outline: A user cannot change the content of their notification
        Given I login as "user@sample.app" with password "password"
        When I change the "<field>" of the notification titled "Booking confirmed" to "<value>"
        Then The response code is 403
        And The notification titled "Booking confirmed" is unchanged

        Examples:
            | field   | value             |
            | title   | Tampered          |
            | body    | Tampered          |
            | data    | {}                |
            | type    | BOOKING_CANCELLED |
            | channel | PUSH              |

    Scenario: Notifications cannot be deleted
        Given I login as "user@sample.app" with password "password"
        When I try to delete the notification titled "Booking confirmed"
        Then The response code is 405
