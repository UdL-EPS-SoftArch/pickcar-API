Feature: Inspection check-out
  In order to close my rental and get my deposit back
  As a driver
  I want my check-out stored with a photo of each position, the mileage and the fuel level, and compared with my check-in

  Background:
    Given There is a registered user with email "owner@sample.app" and password "password"
    And There is a registered user with email "driver@sample.app" and password "password"
    And There is a registered user with email "other@sample.app" and password "password"
    And There is a registered admin with email "admin@sample.app" and password "password"
    And There is a company with CIF "B11600001" owned by "owner@sample.app" with status "APPROVED"
    And There is a vehicle with plate "1160AAA" for company "B11600001" with status "ACTIVE"
    And There is a booking of vehicle "1160AAA" by driver "driver@sample.app"
    And The booking of driver "driver@sample.app" is confirmed for pickup today
    And The booking of driver "driver@sample.app" has a succeeded "DEPOSIT_HOLD" payment of 30000
    And I act as the user "driver@sample.app"
    And I check in the booking of driver "driver@sample.app" with mileage 15000 and fuel level "FULL"

  # Check-out without incidents

  Scenario: A check-out without incidents completes the booking and releases the whole deposit
    When I check out the booking of driver "driver@sample.app" with mileage 15350 and fuel level "FULL"
    Then The booking operation succeeds
    And The "CHECK_OUT" inspection of driver "driver@sample.app" has mileage 15350 and fuel level "FULL"
    And The "CHECK_OUT" inspection of driver "driver@sample.app" has 5 "REQUIRED" photos and 0 "DAMAGE" photos
    And The "CHECK_OUT" inspection of driver "driver@sample.app" has no damage notes
    And The "CHECK_OUT" inspection of driver "driver@sample.app" was recorded just now
    And The booking of driver "driver@sample.app" has stored status "COMPLETED"
    And The booking of driver "driver@sample.app" has only the payments:
      | type            | status    | amountCents |
      | DEPOSIT_HOLD    | SUCCEEDED | 30000       |
      | DEPOSIT_RELEASE | SUCCEEDED | 30000       |

  Scenario: The driver sees their check-out through the API
    Given I check out the booking of driver "driver@sample.app" with mileage 15350 and fuel level "HALF"
    And I login as "driver@sample.app" with password "password"
    When I retrieve the "CHECK_OUT" inspection of driver "driver@sample.app"
    Then The response code is 200
    And The inspection has type "CHECK_OUT", mileage 15350 and fuel level "HALF"
    When I retrieve the photos of the "CHECK_OUT" inspection of driver "driver@sample.app"
    Then The response code is 200
    And The inspection photo list has 5 photos

  Scenario: A booking cannot be checked out twice nor its deposit released twice
    Given I check out the booking of driver "driver@sample.app" with mileage 15350 and fuel level "FULL"
    When I check out the booking of driver "driver@sample.app" with mileage 15400 and fuel level "FULL"
    Then The booking operation fails with "The booking already has a check-out"
    And The "CHECK_OUT" inspection of driver "driver@sample.app" has mileage 15350 and fuel level "FULL"
    And The booking of driver "driver@sample.app" has 1 "DEPOSIT_RELEASE" payments with status "SUCCEEDED"

  Scenario Outline: A check-out with invalid required photos stores nothing and keeps the deposit held
    When I check out the booking of driver "driver@sample.app" with mileage 15350, fuel level "FULL" and the required photos:
      | position   | storagePath              |
      | FRONT      | inspections/front.jpg    |
      | <position> | <path>                   |
      | LEFT       | inspections/left.jpg     |
      | RIGHT      | inspections/right.jpg    |
      | INTERIOR   | inspections/interior.jpg |
    Then The booking operation fails with "<message>"
    And The booking of driver "driver@sample.app" has no "CHECK_OUT" inspection
    And The booking of driver "driver@sample.app" has stored status "ACTIVE"
    And The booking of driver "driver@sample.app" has 0 "DEPOSIT_RELEASE" payments with status "SUCCEEDED"

    Examples:
      | position | path                    | message                            |
      | FRONT    | inspections/front-2.jpg | Duplicate required photo: FRONT    |
      | REAR     |                         | The REAR photo has no storage path |

  Scenario: An admin can check out any booking
    Given I act as the user "admin@sample.app"
    When I check out the booking of driver "driver@sample.app" with mileage 15350 and fuel level "FULL"
    Then The booking operation succeeds
    And The booking of driver "driver@sample.app" has stored status "COMPLETED"

  Scenario: A driver cannot check out another driver's booking
    Given I act as the user "other@sample.app"
    When I check out the booking of driver "driver@sample.app" with mileage 15350 and fuel level "FULL"
    Then The booking operation fails with "Booking not found"
    And The booking of driver "driver@sample.app" has no "CHECK_OUT" inspection
    And The booking of driver "driver@sample.app" has stored status "ACTIVE"

  # Check-out showing differences

  Scenario: The comparison shows the check-in and check-out photo of each position
    Given I check out the booking of driver "driver@sample.app" with mileage 15350, fuel level "HALF" and the required photos:
      | position | storagePath                     |
      | FRONT    | inspections/return-front.jpg    |
      | REAR     | inspections/return-rear.jpg     |
      | LEFT     | inspections/return-left.jpg     |
      | RIGHT    | inspections/return-right.jpg    |
      | INTERIOR | inspections/return-interior.jpg |
    When I compare the inspections of the booking of driver "driver@sample.app"
    Then The booking operation succeeds
    And The comparison shows mileage 15000 to 15350, a distance of 350 km
    And The comparison shows the photos:
      | position | checkIn                  | checkOut                        |
      | FRONT    | inspections/front.jpg    | inspections/return-front.jpg    |
      | REAR     | inspections/rear.jpg     | inspections/return-rear.jpg     |
      | LEFT     | inspections/left.jpg     | inspections/return-left.jpg     |
      | RIGHT    | inspections/right.jpg    | inspections/return-right.jpg    |
      | INTERIOR | inspections/interior.jpg | inspections/return-interior.jpg |

  Scenario: A check-out with the same mileage as the check-in shows no distance
    Given I check out the booking of driver "driver@sample.app" with mileage 15000 and fuel level "FULL"
    When I compare the inspections of the booking of driver "driver@sample.app"
    Then The booking operation succeeds
    And The comparison shows mileage 15000 to 15000, a distance of 0 km
    And The comparison shows fuel level "FULL" to "FULL" and fuel lower "false"

  # Lower fuel level is not charged automatically

  Scenario Outline: Returning the vehicle with less fuel is reported but never charged
    When I check out the booking of driver "driver@sample.app" with mileage 15350 and fuel level "<fuel>"
    Then The booking operation succeeds
    And The booking of driver "driver@sample.app" has only the payments:
      | type            | status    | amountCents |
      | DEPOSIT_HOLD    | SUCCEEDED | 30000       |
      | DEPOSIT_RELEASE | SUCCEEDED | 30000       |
    When I compare the inspections of the booking of driver "driver@sample.app"
    Then The comparison shows fuel level "FULL" to "<fuel>" and fuel lower "true"

    Examples:
      | fuel           |
      | THREE_QUARTERS |
      | HALF           |
      | EMPTY          |
