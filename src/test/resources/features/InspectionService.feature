Feature: Inspection service
  In order to keep the condition of the vehicle on record when I pick it up and return it
  As a driver
  I want to check in and check out my bookings with photos, mileage and fuel level

  Background:
    Given There is a registered user with email "owner@sample.app" and password "password"
    And There is a registered user with email "driver@sample.app" and password "password"
    And There is a registered user with email "other@sample.app" and password "password"
    And There is a company with CIF "B10400001" owned by "owner@sample.app" with status "APPROVED"
    And There is a vehicle with plate "1040AAA" for company "B10400001" with status "ACTIVE"
    And There is a booking of vehicle "1040AAA" by driver "driver@sample.app"

  # checkIn

  Scenario: A driver checks in on the pickup day with the five required photos
    Given The booking of driver "driver@sample.app" is confirmed for pickup today
    And I act as the user "driver@sample.app"
    When I check in the booking of driver "driver@sample.app" with mileage 15000 and fuel level "FULL"
    Then The booking operation succeeds
    And The "CHECK_IN" inspection of driver "driver@sample.app" has mileage 15000 and fuel level "FULL"
    And The "CHECK_IN" inspection of driver "driver@sample.app" has 5 "REQUIRED" photos and 0 "DAMAGE" photos

  Scenario: A driver checks in with damage photos and notes
    Given The booking of driver "driver@sample.app" is confirmed for pickup today
    And I act as the user "driver@sample.app"
    When I check in the booking of driver "driver@sample.app" with mileage 15000 and fuel level "HALF", a damage photo of position "REAR" and notes "Scratch on the rear bumper"
    Then The booking operation succeeds
    And The "CHECK_IN" inspection of driver "driver@sample.app" has 5 "REQUIRED" photos and 1 "DAMAGE" photos
    And The "CHECK_IN" inspection of driver "driver@sample.app" has damage notes "Scratch on the rear bumper"

  Scenario Outline: Check-in requires a photo of each required position
    Given The booking of driver "driver@sample.app" is confirmed for pickup today
    And I act as the user "driver@sample.app"
    When I check in the booking of driver "driver@sample.app" with mileage 15000 and fuel level "FULL" without the "<position>" photo
    Then The booking operation fails with "Missing required photo: <position>"
    And The booking of driver "driver@sample.app" has no "CHECK_IN" inspection

    Examples:
      | position |
      | FRONT    |
      | REAR     |
      | LEFT     |
      | RIGHT    |
      | INTERIOR |

  Scenario Outline: Check-in requires a positive mileage and a fuel level
    Given The booking of driver "driver@sample.app" is confirmed for pickup today
    And I act as the user "driver@sample.app"
    When I check in the booking of driver "driver@sample.app" with mileage <mileage> and fuel level "<fuel>"
    Then The booking operation fails with "<message>"

    Examples:
      | mileage | fuel | message                      |
      | 0       | FULL | Mileage must be positive     |
      | -10     | FULL | Mileage must be positive     |
      | 15000   |      | A fuel level is required     |

  Scenario: Check-in is only allowed on the pickup day
    Given The booking of driver "driver@sample.app" is confirmed with a total of 10000 cents and pickup in 48 hours
    And I act as the user "driver@sample.app"
    When I check in the booking of driver "driver@sample.app" with mileage 15000 and fuel level "FULL"
    Then The booking operation fails with "Check-in is only allowed on the pickup day"

  Scenario Outline: Check-in is only allowed for confirmed bookings
    Given The booking of driver "driver@sample.app" is confirmed for pickup today
    And The booking of driver "driver@sample.app" has status "<status>"
    And I act as the user "driver@sample.app"
    When I check in the booking of driver "driver@sample.app" with mileage 15000 and fuel level "FULL"
    Then The booking operation fails with "Check-in is only allowed for CONFIRMED bookings"

    Examples:
      | status          |
      | PENDING_PAYMENT |
      | CANCELLED       |

  Scenario: A booking cannot be checked in twice
    Given The booking of driver "driver@sample.app" is confirmed for pickup today
    And The booking of driver "driver@sample.app" has a "CHECK_IN" inspection with mileage 15000 and fuel level "FULL"
    And I act as the user "driver@sample.app"
    When I check in the booking of driver "driver@sample.app" with mileage 15100 and fuel level "FULL"
    Then The booking operation fails with "The booking already has a check-in"

  Scenario: A driver cannot check in another driver's booking
    Given The booking of driver "driver@sample.app" is confirmed for pickup today
    And I act as the user "other@sample.app"
    When I check in the booking of driver "driver@sample.app" with mileage 15000 and fuel level "FULL"
    Then The booking operation fails with "Booking not found"
    And The booking of driver "driver@sample.app" has no "CHECK_IN" inspection

  Scenario: An anonymous user cannot check in
    Given The booking of driver "driver@sample.app" is confirmed for pickup today
    When I check in the booking of driver "driver@sample.app" with mileage 15000 and fuel level "FULL"
    Then The booking operation requires authentication

  # checkOut

  Scenario: A driver checks out an active booking
    Given The booking of driver "driver@sample.app" has status "ACTIVE"
    And The booking of driver "driver@sample.app" has a "CHECK_IN" inspection with mileage 15000 and fuel level "FULL"
    And I act as the user "driver@sample.app"
    When I check out the booking of driver "driver@sample.app" with mileage 15350 and fuel level "HALF"
    Then The booking operation succeeds
    And The "CHECK_OUT" inspection of driver "driver@sample.app" has mileage 15350 and fuel level "HALF"
    And The "CHECK_OUT" inspection of driver "driver@sample.app" has 5 "REQUIRED" photos and 0 "DAMAGE" photos

  Scenario: Check-out mileage cannot be lower than at check-in
    Given The booking of driver "driver@sample.app" has status "ACTIVE"
    And The booking of driver "driver@sample.app" has a "CHECK_IN" inspection with mileage 15000 and fuel level "FULL"
    And I act as the user "driver@sample.app"
    When I check out the booking of driver "driver@sample.app" with mileage 14990 and fuel level "FULL"
    Then The booking operation fails with "The check-out mileage cannot be lower than the check-in mileage"
    And The booking of driver "driver@sample.app" has no "CHECK_OUT" inspection

  Scenario: Check-out requires the five required photos
    Given The booking of driver "driver@sample.app" has status "ACTIVE"
    And The booking of driver "driver@sample.app" has a "CHECK_IN" inspection with mileage 15000 and fuel level "FULL"
    And I act as the user "driver@sample.app"
    When I check out the booking of driver "driver@sample.app" with mileage 15350 and fuel level "FULL" without the "INTERIOR" photo
    Then The booking operation fails with "Missing required photo: INTERIOR"

  Scenario Outline: Check-out is only allowed for active bookings
    Given The booking of driver "driver@sample.app" has status "<status>"
    And The booking of driver "driver@sample.app" has a "CHECK_IN" inspection with mileage 15000 and fuel level "FULL"
    And I act as the user "driver@sample.app"
    When I check out the booking of driver "driver@sample.app" with mileage 15350 and fuel level "FULL"
    Then The booking operation fails with "Check-out is only allowed for ACTIVE bookings"

    Examples:
      | status    |
      | CONFIRMED |
      | COMPLETED |

  Scenario: Check-out requires a previous check-in
    Given The booking of driver "driver@sample.app" has status "ACTIVE"
    And I act as the user "driver@sample.app"
    When I check out the booking of driver "driver@sample.app" with mileage 15350 and fuel level "FULL"
    Then The booking operation fails with "The booking has no check-in"
