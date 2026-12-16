Feature: Inspection check-out guards
  In order to trust the check-out as evidence of the vehicle's condition at return
  As a driver
  I want only complete check-outs of my active bookings accepted, with a coherent mileage, and kept unchanged

  Background:
    Given There is a registered user with email "owner@sample.app" and password "password"
    And There is a registered user with email "driver@sample.app" and password "password"
    And There is a registered user with email "other@sample.app" and password "password"
    And There is a registered admin with email "admin@sample.app" and password "password"
    And There is a company with CIF "B12000001" owned by "owner@sample.app" with status "APPROVED"
    And There is a vehicle with plate "1200AAA" for company "B12000001" with status "ACTIVE"
    And There is a booking of vehicle "1200AAA" by driver "driver@sample.app"
    And The booking of driver "driver@sample.app" is confirmed for pickup today
    And I act as the user "driver@sample.app"
    And I check in the booking of driver "driver@sample.app" with mileage 15000 and fuel level "FULL"

  # Missing check-out photos

  Scenario Outline: A check-out without one of the required photos is rejected
    When I check out the booking of driver "driver@sample.app" with mileage 15350 and fuel level "FULL" without the "<position>" photo
    Then The booking operation fails with "Missing required photo: <position>"
    And The booking of driver "driver@sample.app" has no "CHECK_OUT" inspection
    And The booking of driver "driver@sample.app" has stored status "ACTIVE"

    Examples:
      | position |
      | FRONT    |
      | REAR     |
      | LEFT     |
      | RIGHT    |
      | INTERIOR |

  Scenario: A check-out without photos is rejected and can be retried with all of them
    When I check out the booking of driver "driver@sample.app" with mileage 15350, fuel level "FULL" and no photos
    Then The booking operation fails with "Missing required photo: FRONT"
    And The booking of driver "driver@sample.app" has no "CHECK_OUT" inspection
    When I check out the booking of driver "driver@sample.app" with mileage 15350 and fuel level "FULL"
    Then The booking operation succeeds
    And The "CHECK_OUT" inspection of driver "driver@sample.app" has 5 "REQUIRED" photos and 0 "DAMAGE" photos

  Scenario Outline: The check-out photos must be one JPEG or PNG image per position
    When I check out the booking of driver "driver@sample.app" with mileage 15350, fuel level "FULL" and the required photos:
      | position   | storagePath              |
      | FRONT      | inspections/front.jpg    |
      | <position> | <path>                   |
      | LEFT       | inspections/left.jpg     |
      | RIGHT      | inspections/right.jpg    |
      | INTERIOR   | inspections/interior.jpg |
    Then The booking operation fails with "<message>"
    And The booking of driver "driver@sample.app" has no "CHECK_OUT" inspection

    Examples:
      | position | path                    | message                                    |
      | FRONT    | inspections/front-2.jpg | Duplicate required photo: FRONT            |
      | REAR     |                         | The REAR photo has no storage path         |
      | REAR     | inspections/rear.gif    | The REAR photo must be a JPEG or PNG image |

  # Lower mileage

  Scenario Outline: A check-out mileage lower than at check-in is rejected
    When I check out the booking of driver "driver@sample.app" with mileage <mileage> and fuel level "FULL"
    Then The booking operation fails with "The check-out mileage cannot be lower than the check-in mileage"
    And The booking of driver "driver@sample.app" has no "CHECK_OUT" inspection
    And The booking of driver "driver@sample.app" has stored status "ACTIVE"
    And The "CHECK_IN" inspection of driver "driver@sample.app" has mileage 15000 and fuel level "FULL"

    Examples:
      | mileage |
      | 14999   |
      | 1       |

  Scenario Outline: A check-out mileage equal to or higher than at check-in is accepted
    When I check out the booking of driver "driver@sample.app" with mileage <mileage> and fuel level "HALF"
    Then The booking operation succeeds
    And The "CHECK_OUT" inspection of driver "driver@sample.app" has mileage <mileage> and fuel level "HALF"

    Examples:
      | mileage |
      | 15000   |
      | 15001   |

  Scenario Outline: A check-out with an invalid mileage or no fuel level stores nothing
    When I check out the booking of driver "driver@sample.app" with mileage <mileage> and fuel level "<fuel>"
    Then The booking operation fails with "<message>"
    And The booking of driver "driver@sample.app" has no "CHECK_OUT" inspection

    Examples:
      | mileage | fuel | message                  |
      | 0       | HALF | Mileage must be positive |
      | -1      | HALF | Mileage must be positive |
      | 15350   |      | A fuel level is required |

  # Only on an ACTIVE booking

  Scenario Outline: Check-out is rejected if the booking is not ACTIVE
    Given The booking of driver "driver@sample.app" has status "<status>"
    When I check out the booking of driver "driver@sample.app" with mileage 15350 and fuel level "FULL"
    Then The booking operation fails with "Check-out is only allowed for ACTIVE bookings"
    And The booking of driver "driver@sample.app" has no "CHECK_OUT" inspection
    And The booking of driver "driver@sample.app" has stored status "<status>"

    Examples:
      | status          |
      | PENDING_PAYMENT |
      | CONFIRMED       |
      | COMPLETED       |
      | CANCELLED       |
      | EXPIRED         |

  # Immutability

  Scenario: A second check-out is rejected and the first one is kept
    When I check out the booking of driver "driver@sample.app" with mileage 15350 and fuel level "HALF"
    Then The booking operation succeeds
    When I check out the booking of driver "driver@sample.app" with mileage 15400 and fuel level "FULL"
    Then The booking operation fails with "The booking already has a check-out"
    And The "CHECK_OUT" inspection of driver "driver@sample.app" has mileage 15350 and fuel level "HALF"
    And The "CHECK_OUT" inspection of driver "driver@sample.app" has 5 "REQUIRED" photos and 0 "DAMAGE" photos
    And The "CHECK_IN" inspection of driver "driver@sample.app" has mileage 15000 and fuel level "FULL"
    And The booking of driver "driver@sample.app" has stored status "COMPLETED"

  Scenario: A check-out and its photos cannot be modified or deleted through the API
    Given I check out the booking of driver "driver@sample.app" with mileage 15350 and fuel level "HALF"
    And I login as "driver@sample.app" with password "password"
    When I try to modify the "CHECK_OUT" inspection of driver "driver@sample.app" with mileage 1
    Then The response code is 405
    When I try to delete the "CHECK_OUT" inspection of driver "driver@sample.app"
    Then The response code is 405
    When I try to delete the "FRONT" photo of the "CHECK_OUT" inspection of driver "driver@sample.app"
    Then The response code is 405
    And The "CHECK_OUT" inspection of driver "driver@sample.app" has mileage 15350 and fuel level "HALF"
    And The "CHECK_OUT" inspection of driver "driver@sample.app" has 5 "REQUIRED" photos and 0 "DAMAGE" photos

  # Access control

  Scenario: Another driver cannot check out the booking, and the driver still can
    Given I act as the user "other@sample.app"
    When I check out the booking of driver "driver@sample.app" with mileage 15350 and fuel level "FULL"
    Then The booking operation fails with "Booking not found"
    And The booking of driver "driver@sample.app" has no "CHECK_OUT" inspection
    And The booking of driver "driver@sample.app" has stored status "ACTIVE"
    Given I act as the user "driver@sample.app"
    When I check out the booking of driver "driver@sample.app" with mileage 15350 and fuel level "FULL"
    Then The booking operation succeeds

  Scenario: An anonymous user cannot check out the booking
    Given I act as an anonymous user
    When I check out the booking of driver "driver@sample.app" with mileage 15350 and fuel level "FULL"
    Then The booking operation requires authentication
    And The booking of driver "driver@sample.app" has no "CHECK_OUT" inspection

  Scenario: Another driver cannot see the check-out through the API
    Given I check out the booking of driver "driver@sample.app" with mileage 15350 and fuel level "FULL"
    And I login as "other@sample.app" with password "password"
    When I retrieve the "CHECK_OUT" inspection of driver "driver@sample.app"
    Then The response code is 404

  Scenario: An admin can check out on behalf of the driver
    Given I act as the user "admin@sample.app"
    When I check out the booking of driver "driver@sample.app" with mileage 15350 and fuel level "FULL"
    Then The booking operation succeeds
    And The booking of driver "driver@sample.app" has stored status "COMPLETED"
