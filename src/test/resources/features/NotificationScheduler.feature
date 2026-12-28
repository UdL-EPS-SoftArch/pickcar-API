Feature: Notification scheduler
  In order not to miss the pickup nor the return of my rental
  As a driver
  I want to be reminded 24 hours before the pickup and 2 hours before the return

  Background:
    Given There is a registered user with email "owner@sample.app" and password "password"
    And There is a registered user with email "driver@sample.app" and password "password"
    And There is a company with CIF "B15800001" owned by "owner@sample.app" with status "APPROVED"
    And There is a vehicle with plate "1580AAA" for company "B15800001" with status "ACTIVE"
    And There is a booking of vehicle "1580AAA" by driver "driver@sample.app"

  # REMINDER_24H

  Scenario Outline: The pickup reminder is sent from 24 hours before the pickup
    Given The booking of driver "driver@sample.app" is confirmed with a total of 10000 cents and pickup in <hours> hours
    When The notification scheduler runs
    Then "driver@sample.app" has received "REMINDER_24H" by "<channels>"
    And "owner@sample.app" has received "REMINDER_24H" by ""

    Examples:
      | hours | channels    |
      | 24    |             |
      | 23    | EMAIL, PUSH |
      | 3     | EMAIL, PUSH |
      | -1    |             |

  Scenario: The pickup reminder is sent only once
    Given The booking of driver "driver@sample.app" is confirmed with a total of 10000 cents and pickup in 23 hours
    When The notification scheduler runs
    And The notification scheduler runs
    Then "driver@sample.app" has received "REMINDER_24H" by "EMAIL, PUSH"

  Scenario: The pickup reminder respects the preferences of the driver
    Given The booking of driver "driver@sample.app" is confirmed with a total of 10000 cents and pickup in 23 hours
    And "driver@sample.app" has the "REMINDER_24H" notifications by "EMAIL" disabled
    When The notification scheduler runs
    Then "driver@sample.app" has received "REMINDER_24H" by "PUSH"

  Scenario Outline: The pickup reminder is only sent for CONFIRMED bookings
    Given The booking of driver "driver@sample.app" is confirmed with a total of 10000 cents and pickup in 23 hours
    And The booking of driver "driver@sample.app" has status "<status>"
    When The notification scheduler runs
    Then "driver@sample.app" has received "REMINDER_24H" by ""

    Examples:
      | status          |
      | PENDING_PAYMENT |
      | CANCELLED       |
      | EXPIRED         |

  # RETURN_NOTICE

  Scenario Outline: The return notice is sent from 2 hours before the return
    Given The booking of driver "driver@sample.app" is "ACTIVE" with return in <minutes> minutes
    When The notification scheduler runs
    Then "driver@sample.app" has received "RETURN_NOTICE" by "<channels>"
    And "driver@sample.app" has received "REMINDER_24H" by ""

    Examples:
      | minutes | channels    |
      | 125     |             |
      | 115     | EMAIL, PUSH |
      | -5      |             |

  Scenario: The return notice is sent only once
    Given The booking of driver "driver@sample.app" is "ACTIVE" with return in 115 minutes
    When The notification scheduler runs
    And The notification scheduler runs
    Then "driver@sample.app" has received "RETURN_NOTICE" by "EMAIL, PUSH"

  Scenario Outline: The return notice is not sent if the vehicle is not with the driver
    Given The booking of driver "driver@sample.app" is "<status>" with return in 115 minutes
    When The notification scheduler runs
    Then "driver@sample.app" has received "RETURN_NOTICE" by ""

    Examples:
      | status    |
      | CONFIRMED |
      | COMPLETED |
