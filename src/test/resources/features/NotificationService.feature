Feature: Notification service
  In order to be informed of what matters to me without being disturbed by the rest
  As a user
  I want the notifications sent to me to respect my preferences, except the mandatory ones

  Background:
    Given There is a registered user with email "user@sample.app" and password "password"
    And There is a registered user with email "another@sample.app" and password "password"
    And There is a registered admin with email "admin@sample.app" and password "password"

  # send: defaults, disabled preferences and channel selection

  Scenario: Every type but MARKETING is enabled by default
    When The system sends a "REMINDER_24H" notification to "user@sample.app" by "EMAIL, PUSH"
    Then The booking operation succeeds
    And "user@sample.app" has received "REMINDER_24H" by "EMAIL, PUSH"
    And The last sent notifications are unread, with title, body and the data sent

  Scenario: MARKETING is disabled by default
    When The system sends a "MARKETING" notification to "user@sample.app" by "EMAIL, PUSH"
    Then The booking operation succeeds
    And "user@sample.app" has received "MARKETING" by ""

  Scenario: MARKETING is sent only by the channel the user enabled
    Given "user@sample.app" has the "MARKETING" notifications by "PUSH" enabled
    When The system sends a "MARKETING" notification to "user@sample.app" by "EMAIL, PUSH"
    Then "user@sample.app" has received "MARKETING" by "PUSH"

  Scenario: A notification is not sent by a channel the user disabled
    Given "user@sample.app" has the "REMINDER_24H" notifications by "EMAIL" disabled
    When The system sends a "REMINDER_24H" notification to "user@sample.app" by "EMAIL, PUSH"
    And The system sends a "REMINDER_24H" notification to "another@sample.app" by "EMAIL, PUSH"
    Then "user@sample.app" has received "REMINDER_24H" by "PUSH"
    And "another@sample.app" has received "REMINDER_24H" by "EMAIL, PUSH"

  Scenario: A notification is sent only by the requested channels
    When The system sends a "RETURN_NOTICE" notification to "user@sample.app" by "PUSH"
    Then "user@sample.app" has received "RETURN_NOTICE" by "PUSH"

  Scenario: At least a channel is required
    When The system sends a "RETURN_NOTICE" notification to "user@sample.app" by ""
    Then The booking operation fails with "At least one channel is required"

  # sendMandatory

  Scenario: A mandatory notification is sent by every channel, whatever the preferences
    Given "user@sample.app" has the "BOOKING_CANCELLED" notifications by "EMAIL" disabled
    When The system sends a mandatory "BOOKING_CANCELLED" notification to "user@sample.app"
    Then The booking operation succeeds
    And "user@sample.app" has received "BOOKING_CANCELLED" by "EMAIL, PUSH"

  Scenario Outline: Only mandatory types can be sent as mandatory
    When The system sends a mandatory "<type>" notification to "user@sample.app"
    Then The booking operation fails with "<type> notifications are not mandatory"
    And "user@sample.app" has received "<type>" by ""

    Examples:
      | type             |
      | REMINDER_24H     |
      | RETURN_NOTICE    |
      | BOOKING_RECEIVED |
      | MARKETING        |

  # markAsRead and getNotifications

  Scenario: The recipient marks a notification as read
    Given There is a "REMINDER_24H" notification titled "Reminder" for "user@sample.app"
    And I act as the user "user@sample.app"
    When I mark as read with the service the notification titled "Reminder"
    Then The booking operation succeeds
    And The notification titled "Reminder" is read

  Scenario: A user cannot mark as read the notification of another user with the service
    Given There is a "REMINDER_24H" notification titled "Reminder" for "user@sample.app"
    And I act as the user "another@sample.app"
    When I mark as read with the service the notification titled "Reminder"
    Then The booking operation is denied
    And The notification titled "Reminder" is unread

  Scenario Outline: A user and an ADMIN get the notifications of the user, most recent first
    Given There is a "REMINDER_24H" notification titled "First" for "user@sample.app"
    And There is a "RETURN_NOTICE" notification titled "Second" for "user@sample.app"
    And There is a "RETURN_NOTICE" notification titled "Not mine" for "another@sample.app"
    And I act as the user "<email>"
    When I get with the service the notifications of "user@sample.app"
    Then The booking operation succeeds
    And The notifications obtained are "Second, First"

    Examples:
      | email            |
      | user@sample.app  |
      | admin@sample.app |

  Scenario: A user cannot get the notifications of another user
    Given I act as the user "another@sample.app"
    When I get with the service the notifications of "user@sample.app"
    Then The booking operation is denied

  Scenario: An anonymous user cannot get notifications
    Given I act as an anonymous user
    When I get with the service the notifications of "user@sample.app"
    Then The booking operation requires authentication

  # updatePreferences

  Scenario: A user updates their preferences, changing the existing ones and adding the new ones
    Given "user@sample.app" has the "REMINDER_24H" notifications by "EMAIL" enabled
    And I act as the user "user@sample.app"
    When I update the notification preferences of "user@sample.app" to
      | type         | channel | enabled |
      | REMINDER_24H | EMAIL   | false   |
      | MARKETING    | PUSH    | true    |
    Then The booking operation succeeds
    And "user@sample.app" has 2 notification preferences
    And "user@sample.app" has a preference with "REMINDER_24H" by "EMAIL" disabled

  Scenario: Mandatory notifications cannot be disabled, and none of the changes is applied
    Given I act as the user "user@sample.app"
    When I update the notification preferences of "user@sample.app" to
      | type              | channel | enabled |
      | REMINDER_24H      | EMAIL   | false   |
      | BOOKING_CONFIRMED | EMAIL   | false   |
    Then The booking operation fails with "BOOKING_CONFIRMED notifications are mandatory and cannot be disabled"
    And "user@sample.app" has 0 notification preferences

  Scenario: A user cannot update the preferences of another user
    Given I act as the user "another@sample.app"
    When I update the notification preferences of "user@sample.app" to
      | type         | channel | enabled |
      | REMINDER_24H | EMAIL   | false   |
    Then The booking operation is denied
    And "user@sample.app" has 0 notification preferences
