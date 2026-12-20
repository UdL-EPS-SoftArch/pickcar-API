Feature: Inspection check-in
  In order to prove the condition of the vehicle when I pick it up
  As a driver
  I want my check-in stored with a photo of each position, the mileage, the fuel level and any existing damage

  Background:
    Given There is a registered user with email "owner@sample.app" and password "password"
    And There is a registered user with email "driver@sample.app" and password "password"
    And There is a company with CIF "B10800001" owned by "owner@sample.app" with status "APPROVED"
    And There is a vehicle with plate "1080AAA" for company "B10800001" with status "ACTIVE"
    And There is a booking of vehicle "1080AAA" by driver "driver@sample.app"
    And The booking of driver "driver@sample.app" is confirmed for pickup today
    And I act as the user "driver@sample.app"

  # Complete check-in

  Scenario: A complete check-in stores a photo of each position and is recorded now
    When I check in the booking of driver "driver@sample.app" with mileage 15000 and fuel level "FULL"
    Then The booking operation succeeds
    And The "CHECK_IN" inspection of driver "driver@sample.app" has the "REQUIRED" photos:
      | position | storagePath              |
      | FRONT    | inspections/front.jpg    |
      | REAR     | inspections/rear.jpg     |
      | LEFT     | inspections/left.jpg     |
      | RIGHT    | inspections/right.jpg    |
      | INTERIOR | inspections/interior.jpg |
    And The "CHECK_IN" inspection of driver "driver@sample.app" has no damage notes
    And The "CHECK_IN" inspection of driver "driver@sample.app" was recorded just now

  Scenario: The driver sees their check-in and its photos through the API
    When I check in the booking of driver "driver@sample.app" with mileage 15000 and fuel level "THREE_QUARTERS"
    And I login as "driver@sample.app" with password "password"
    And I retrieve the "CHECK_IN" inspection of driver "driver@sample.app"
    Then The response code is 200
    And The inspection has type "CHECK_IN", mileage 15000 and fuel level "THREE_QUARTERS"
    When I retrieve the photos of the "CHECK_IN" inspection of driver "driver@sample.app"
    Then The response code is 200
    And The inspection photo list has 5 photos

  Scenario Outline: Every fuel level is accepted at check-in
    When I check in the booking of driver "driver@sample.app" with mileage 1 and fuel level "<fuel>"
    Then The booking operation succeeds
    And The "CHECK_IN" inspection of driver "driver@sample.app" has mileage 1 and fuel level "<fuel>"

    Examples:
      | fuel           |
      | FULL           |
      | THREE_QUARTERS |
      | HALF           |
      | EMPTY          |

  # Optional damage photos and notes

  Scenario: A check-in records several damage photos with their notes
    When I check in the booking of driver "driver@sample.app" with mileage 15000, fuel level "HALF" and the damage photos:
      | position | storagePath                 | note             |
      | LEFT     | inspections/damage-left.jpg | Dent on the door |
      | INTERIOR | inspections/damage-seat.jpg |                  |
    Then The booking operation succeeds
    And The "CHECK_IN" inspection of driver "driver@sample.app" has 5 "REQUIRED" photos and 2 "DAMAGE" photos
    And The "CHECK_IN" inspection of driver "driver@sample.app" has the "DAMAGE" photos:
      | position | storagePath                 | note             |
      | LEFT     | inspections/damage-left.jpg | Dent on the door |
      | INTERIOR | inspections/damage-seat.jpg |                  |
    And The "CHECK_IN" inspection of driver "driver@sample.app" has no damage notes

  Scenario: A check-in records damage notes without damage photos
    When I check in the booking of driver "driver@sample.app" with mileage 15000, fuel level "FULL" and damage notes "Small chip on the windscreen"
    Then The booking operation succeeds
    And The "CHECK_IN" inspection of driver "driver@sample.app" has 5 "REQUIRED" photos and 0 "DAMAGE" photos
    And The "CHECK_IN" inspection of driver "driver@sample.app" has damage notes "Small chip on the windscreen"

  Scenario: Blank damage notes are not stored
    When I check in the booking of driver "driver@sample.app" with mileage 15000, fuel level "FULL" and damage notes "   "
    Then The booking operation succeeds
    And The "CHECK_IN" inspection of driver "driver@sample.app" has no damage notes

  Scenario: Damage notes longer than 1000 characters are rejected
    When I check in the booking of driver "driver@sample.app" with mileage 15000, fuel level "FULL" and damage notes of 1001 characters
    Then The booking operation fails with "The damage notes must be at most 1000 characters"
    And The booking of driver "driver@sample.app" has no "CHECK_IN" inspection

  Scenario: A damage photo needs a storage path
    When I check in the booking of driver "driver@sample.app" with mileage 15000, fuel level "FULL" and the damage photos:
      | position | storagePath | note             |
      | REAR     |             | Scratched bumper |
    Then The booking operation fails with "The REAR photo has no storage path"
    And The booking of driver "driver@sample.app" has no "CHECK_IN" inspection

  # Missing or wrong required photos

  Scenario: A check-in without photos is rejected and can be retried with all of them
    When I check in the booking of driver "driver@sample.app" with mileage 15000, fuel level "FULL" and no photos
    Then The booking operation fails with "Missing required photo: FRONT"
    And The booking of driver "driver@sample.app" has no "CHECK_IN" inspection
    When I check in the booking of driver "driver@sample.app" with mileage 15000 and fuel level "FULL"
    Then The booking operation succeeds
    And The "CHECK_IN" inspection of driver "driver@sample.app" has 5 "REQUIRED" photos and 0 "DAMAGE" photos

  Scenario Outline: The required photos must be one per position and have a storage path
    When I check in the booking of driver "driver@sample.app" with mileage 15000, fuel level "FULL" and the required photos:
      | position   | storagePath              |
      | FRONT      | inspections/front.jpg    |
      | <position> | <path>                   |
      | LEFT       | inspections/left.jpg     |
      | RIGHT      | inspections/right.jpg    |
      | INTERIOR   | inspections/interior.jpg |
    Then The booking operation fails with "<message>"
    And The booking of driver "driver@sample.app" has no "CHECK_IN" inspection

    Examples:
      | position | path                    | message                            |
      | FRONT    | inspections/front-2.jpg | Duplicate required photo: FRONT    |
      | REAR     |                         | The REAR photo has no storage path |

  # Invalid mileage or fuel level

  Scenario: A check-in without mileage is rejected
    When I check in the booking of driver "driver@sample.app" with fuel level "FULL" and no mileage
    Then The booking operation fails with "Mileage must be positive"
    And The booking of driver "driver@sample.app" has no "CHECK_IN" inspection

  Scenario Outline: A check-in with an invalid mileage or no fuel level stores nothing
    When I check in the booking of driver "driver@sample.app" with mileage <mileage> and fuel level "<fuel>"
    Then The booking operation fails with "<message>"
    And The booking of driver "driver@sample.app" has no "CHECK_IN" inspection

    Examples:
      | mileage | fuel | message                  |
      | 0       | HALF | Mileage must be positive |
      | -1      | HALF | Mileage must be positive |
      | 15000   |      | A fuel level is required |
