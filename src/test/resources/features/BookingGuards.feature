Feature: Booking guards
  In order to only rent available vehicles to trusted drivers
  As the PickCar platform
  I want to reject bookings from unverified users, for unavailable vehicles, with invalid dates or in a race

  Background:
    Given There is a registered user with email "owner@sample.app" and password "password"
    And There is a registered user with email "driver@sample.app" and password "password"
    And There is a registered user with email "other@sample.app" and password "password"
    And There is a registered user with email "new@sample.app" and password "password"
    And There is a registered admin with email "admin@sample.app" and password "password"
    And There is a driver profile for user "driver@sample.app" with status "APPROVED"
    And There is a company with CIF "B80000001" owned by "owner@sample.app" with status "APPROVED"
    And There is a vehicle with plate "8080AAA" for company "B80000001" with status "ACTIVE"

  # Who can book

  Scenario Outline: A driver whose profile is <status> cannot book
    Given There is a driver profile for user "other@sample.app" with status "<status>"
    And I act as the user "other@sample.app"
    When I start a booking of vehicle "8080AAA" for driver "other@sample.app" starting in 10 days for 2 days
    Then The booking operation fails with "The driver must be verified before booking"

    Examples:
      | status   |
      | PENDING  |
      | REJECTED |

  Scenario: A user without a driver profile cannot book
    Given I act as the user "new@sample.app"
    When I start a booking of vehicle "8080AAA" for driver "new@sample.app" starting in 10 days for 2 days
    Then The booking operation fails with "The driver must be verified before booking"

  Scenario: Only drivers can book
    Given There is a driver profile for user "new@sample.app" with status "APPROVED"
    And The user "new@sample.app" has role "COMPANY_STAFF"
    And I act as the user "new@sample.app"
    When I start a booking of vehicle "8080AAA" for driver "new@sample.app" starting in 10 days for 2 days
    Then The booking operation fails with "Only drivers can book vehicles"

  Scenario: An admin cannot book on behalf of an unverified driver
    Given I login as "admin@sample.app" with password "password"
    When I create a booking of vehicle "8080AAA" for driver "new@sample.app" starting in 10 days for 2 days
    Then The response code is 400
    And The error message is "The driver must be verified before booking"

  # Vehicle availability

  Scenario Outline: A <status> vehicle cannot be booked
    Given There is a vehicle with plate "<plate>" for company "B80000001" with status "<status>"
    And I act as the user "driver@sample.app"
    When I start a booking of vehicle "<plate>" for driver "driver@sample.app" starting in 10 days for 2 days
    Then The booking operation fails with "Only ACTIVE vehicles can be booked"

    Examples:
      | plate   | status   |
      | 8080PPP | PENDING  |
      | 8080QQQ | PAUSED   |
      | 8080RRR | REJECTED |
      | 8080SSS | RETIRED  |

  Scenario Outline: A <status> booking blocks the vehicle for an overlapping period
    Given There is a booking of vehicle "8080AAA" by driver "other@sample.app"
    And The booking of driver "other@sample.app" has status "<status>"
    And I act as the user "driver@sample.app"
    When I start a booking of vehicle "8080AAA" for driver "driver@sample.app" starting in 2 days for 2 days
    Then The booking operation fails with "The vehicle is not available for the requested period"

    Examples:
      | status          |
      | PENDING_PAYMENT |
      | CONFIRMED       |
      | ACTIVE          |

  Scenario Outline: A <status> booking does not block the vehicle
    Given There is a booking of vehicle "8080AAA" by driver "other@sample.app"
    And The booking of driver "other@sample.app" has status "<status>"
    And I act as the user "driver@sample.app"
    When I start a booking of vehicle "8080AAA" for driver "driver@sample.app" starting in 2 days for 2 days
    Then The booking operation succeeds

    Examples:
      | status    |
      | CANCELLED |
      | EXPIRED   |
      | COMPLETED |

  Scenario: A booking can start right when another one of the same vehicle ends
    Given There is a booking of vehicle "8080AAA" by driver "other@sample.app"
    And I act as the user "driver@sample.app"
    When I start a booking of vehicle "8080AAA" for driver "driver@sample.app" right after the booking of driver "other@sample.app" for 2 days
    Then The booking operation succeeds

  # Concurrent booking attempt

  Scenario: Two drivers try to book the same vehicle at the same time
    Given There is a driver profile for user "other@sample.app" with status "APPROVED"
    When Drivers "driver@sample.app" and "other@sample.app" start a booking of vehicle "8080AAA" at the same time starting in 10 days for 2 days
    Then Only one of the concurrent bookings succeeds and the other fails with "The vehicle is not available for the requested period"
    And Only 1 booking of vehicle "8080AAA" is stored for the concurrent drivers

  # Invalid dates

  Scenario: A booking cannot start in the past
    Given I act as the user "driver@sample.app"
    When I start a booking of vehicle "8080AAA" for driver "driver@sample.app" starting 1 days ago for 2 days
    Then The booking operation fails with "Pickup time cannot be in the past"

  Scenario: A booking cannot return before its pickup
    Given I act as the user "driver@sample.app"
    When I start a booking of vehicle "8080AAA" for driver "driver@sample.app" starting in 10 days and returning 1 days before the pickup
    Then The booking operation fails with "Return time must be after pickup time"

  Scenario: A booking needs pickup and return times
    Given I act as the user "driver@sample.app"
    When I start a booking of vehicle "8080AAA" for driver "driver@sample.app" without dates
    Then The booking operation fails with "Pickup and return times are required"

  Scenario: An admin cannot create a booking that starts in the past
    Given I login as "admin@sample.app" with password "password"
    When I create a booking of vehicle "8080AAA" for driver "driver@sample.app" starting 1 days ago for 2 days
    Then The response code is 400
    And The error message is "Pickup time cannot be in the past"
