Feature: Inspection check-in guards
  In order to trust the check-in as evidence of the vehicle's condition
  As a driver
  I want only valid photos accepted and a single, unchangeable check-in, done by me on the pickup day

  Background:
    Given There is a registered user with email "owner@sample.app" and password "password"
    And There is a registered user with email "driver@sample.app" and password "password"
    And There is a registered user with email "other@sample.app" and password "password"
    And There is a registered admin with email "admin@sample.app" and password "password"
    And There is a company with CIF "B11200001" owned by "owner@sample.app" with status "APPROVED"
    And There is a vehicle with plate "1120AAA" for company "B11200001" with status "ACTIVE"
    And There is a booking of vehicle "1120AAA" by driver "driver@sample.app"
    And The booking of driver "driver@sample.app" is confirmed for pickup today
    And I act as the user "driver@sample.app"

  # Invalid photo format

  Scenario Outline: A required photo that is not a JPEG or PNG image is rejected
    When I check in the booking of driver "driver@sample.app" with mileage 15000, fuel level "FULL" and the required photos:
      | position | storagePath              |
      | FRONT    | <path>                   |
      | REAR     | inspections/rear.jpg     |
      | LEFT     | inspections/left.jpg     |
      | RIGHT    | inspections/right.jpg    |
      | INTERIOR | inspections/interior.jpg |
    Then The booking operation fails with "The FRONT photo must be a JPEG or PNG image"
    And The booking of driver "driver@sample.app" has no "CHECK_IN" inspection
    And The booking of driver "driver@sample.app" has stored status "CONFIRMED"

    Examples:
      | path                  |
      | inspections/front.gif |
      | inspections/front.pdf |
      | inspections/front     |

  Scenario: A damage photo that is not a JPEG or PNG image is rejected
    When I check in the booking of driver "driver@sample.app" with mileage 15000, fuel level "FULL" and the damage photos:
      | position | storagePath             | note             |
      | REAR     | inspections/damage.heic | Scratched bumper |
    Then The booking operation fails with "The REAR photo must be a JPEG or PNG image"
    And The booking of driver "driver@sample.app" has no "CHECK_IN" inspection

  Scenario Outline: JPEG and PNG photos are accepted whatever the case of their extension
    When I check in the booking of driver "driver@sample.app" with mileage 15000, fuel level "FULL" and the required photos:
      | position | storagePath              |
      | FRONT    | <path>                   |
      | REAR     | inspections/rear.jpg     |
      | LEFT     | inspections/left.jpg     |
      | RIGHT    | inspections/right.jpg    |
      | INTERIOR | inspections/interior.jpg |
    Then The booking operation succeeds
    And The "CHECK_IN" inspection of driver "driver@sample.app" has 5 "REQUIRED" photos and 0 "DAMAGE" photos

    Examples:
      | path                   |
      | inspections/front.jpeg |
      | inspections/front.png  |
      | inspections/front.JPG  |

  # Immutability and no duplicate

  Scenario: A second check-in is rejected and the first one is kept
    When I check in the booking of driver "driver@sample.app" with mileage 15000 and fuel level "FULL"
    Then The booking operation succeeds
    When I check in the booking of driver "driver@sample.app" with mileage 15100 and fuel level "HALF"
    Then The booking operation fails with "The booking already has a check-in"
    And The "CHECK_IN" inspection of driver "driver@sample.app" has mileage 15000 and fuel level "FULL"
    And The "CHECK_IN" inspection of driver "driver@sample.app" has 5 "REQUIRED" photos and 0 "DAMAGE" photos

  Scenario: A check-in and its photos cannot be modified or deleted through the API
    Given I check in the booking of driver "driver@sample.app" with mileage 15000 and fuel level "FULL"
    And I login as "driver@sample.app" with password "password"
    When I try to modify the "CHECK_IN" inspection of driver "driver@sample.app" with mileage 1
    Then The response code is 405
    When I try to delete the "CHECK_IN" inspection of driver "driver@sample.app"
    Then The response code is 405
    When I try to delete the "FRONT" photo of the "CHECK_IN" inspection of driver "driver@sample.app"
    Then The response code is 405
    And The "CHECK_IN" inspection of driver "driver@sample.app" has mileage 15000 and fuel level "FULL"
    And The "CHECK_IN" inspection of driver "driver@sample.app" has 5 "REQUIRED" photos and 0 "DAMAGE" photos

  # Only on a confirmed booking and its pickup day

  Scenario Outline: Check-in is rejected before or after the pickup day
    Given The booking of driver "driver@sample.app" is confirmed for pickup in <days> days
    When I check in the booking of driver "driver@sample.app" with mileage 15000 and fuel level "FULL"
    Then The booking operation fails with "Check-in is only allowed on the pickup day"
    And The booking of driver "driver@sample.app" has no "CHECK_IN" inspection
    And The booking of driver "driver@sample.app" has stored status "CONFIRMED"

    Examples:
      | days |
      | 1    |
      | -1   |

  Scenario Outline: Check-in is rejected on the pickup day if the booking is not confirmed
    Given The booking of driver "driver@sample.app" has status "<status>"
    When I check in the booking of driver "driver@sample.app" with mileage 15000 and fuel level "FULL"
    Then The booking operation fails with "Check-in is only allowed for CONFIRMED bookings"
    And The booking of driver "driver@sample.app" has no "CHECK_IN" inspection
    And The booking of driver "driver@sample.app" has stored status "<status>"

    Examples:
      | status          |
      | PENDING_PAYMENT |
      | ACTIVE          |
      | COMPLETED       |
      | CANCELLED       |
      | EXPIRED         |

  # Access control

  Scenario: Another driver cannot check in the booking, and the driver still can
    Given I act as the user "other@sample.app"
    When I check in the booking of driver "driver@sample.app" with mileage 15000 and fuel level "FULL"
    Then The booking operation fails with "Booking not found"
    And The booking of driver "driver@sample.app" has no "CHECK_IN" inspection
    And The booking of driver "driver@sample.app" has stored status "CONFIRMED"
    Given I act as the user "driver@sample.app"
    When I check in the booking of driver "driver@sample.app" with mileage 15000 and fuel level "FULL"
    Then The booking operation succeeds

  Scenario: Another driver cannot see the check-in through the API
    Given I check in the booking of driver "driver@sample.app" with mileage 15000 and fuel level "FULL"
    And I login as "other@sample.app" with password "password"
    When I retrieve the "CHECK_IN" inspection of driver "driver@sample.app"
    Then The response code is 404

  Scenario: An admin can check in on behalf of the driver
    Given I act as the user "admin@sample.app"
    When I check in the booking of driver "driver@sample.app" with mileage 15000 and fuel level "FULL"
    Then The booking operation succeeds
    And The booking of driver "driver@sample.app" has stored status "ACTIVE"
