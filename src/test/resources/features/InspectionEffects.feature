Feature: Inspection effects
  In order to start and close my rental and get my deposit back
  As a driver
  I want check-in and check-out to update my booking and to compare the vehicle at pickup and return

  Background:
    Given There is a registered user with email "owner@sample.app" and password "password"
    And There is a registered user with email "driver@sample.app" and password "password"
    And There is a registered user with email "other@sample.app" and password "password"
    And There is a registered admin with email "admin@sample.app" and password "password"
    And There is a company with CIF "B10600001" owned by "owner@sample.app" with status "APPROVED"
    And There is a vehicle with plate "1060AAA" for company "B10600001" with status "ACTIVE"
    And There is a booking of vehicle "1060AAA" by driver "driver@sample.app"
    And The booking of driver "driver@sample.app" is confirmed for pickup today

  # Booking status transitions and deposit release

  Scenario: Check-in moves the booking to ACTIVE
    Given I act as the user "driver@sample.app"
    When I check in the booking of driver "driver@sample.app" with mileage 15000 and fuel level "FULL"
    Then The booking operation succeeds
    And The booking of driver "driver@sample.app" has stored status "ACTIVE"

  Scenario: A rejected check-in leaves the booking CONFIRMED
    Given I act as the user "driver@sample.app"
    When I check in the booking of driver "driver@sample.app" with mileage 15000 and fuel level "FULL" without the "FRONT" photo
    Then The booking operation fails with "Missing required photo: FRONT"
    And The booking of driver "driver@sample.app" has stored status "CONFIRMED"

  Scenario: Check-out completes the booking and releases the deposit
    Given The booking of driver "driver@sample.app" has a succeeded "DEPOSIT_HOLD" payment of 30000
    And I act as the user "driver@sample.app"
    And I check in the booking of driver "driver@sample.app" with mileage 15000 and fuel level "FULL"
    When I check out the booking of driver "driver@sample.app" with mileage 15350 and fuel level "FULL"
    Then The booking operation succeeds
    And The booking of driver "driver@sample.app" has stored status "COMPLETED"
    And The booking of driver "driver@sample.app" has 1 "DEPOSIT_RELEASE" payments with status "SUCCEEDED"

  Scenario: Check-out of a booking without a deposit hold completes it without releasing anything
    Given I act as the user "driver@sample.app"
    And I check in the booking of driver "driver@sample.app" with mileage 15000 and fuel level "FULL"
    When I check out the booking of driver "driver@sample.app" with mileage 15350 and fuel level "FULL"
    Then The booking operation succeeds
    And The booking of driver "driver@sample.app" has stored status "COMPLETED"
    And The booking of driver "driver@sample.app" has 0 "DEPOSIT_RELEASE" payments with status "SUCCEEDED"

  Scenario: Check-out does not release a deposit that was already captured
    Given The booking of driver "driver@sample.app" has a succeeded "DEPOSIT_HOLD" payment of 30000
    And The booking of driver "driver@sample.app" has a succeeded "DEPOSIT_CAPTURE" payment of 30000
    And I act as the user "driver@sample.app"
    And I check in the booking of driver "driver@sample.app" with mileage 15000 and fuel level "FULL"
    When I check out the booking of driver "driver@sample.app" with mileage 15350 and fuel level "FULL"
    Then The booking operation succeeds
    And The booking of driver "driver@sample.app" has stored status "COMPLETED"
    And The booking of driver "driver@sample.app" has 0 "DEPOSIT_RELEASE" payments with status "SUCCEEDED"

  Scenario: A rejected check-out keeps the booking ACTIVE and the deposit held
    Given The booking of driver "driver@sample.app" has a succeeded "DEPOSIT_HOLD" payment of 30000
    And I act as the user "driver@sample.app"
    And I check in the booking of driver "driver@sample.app" with mileage 15000 and fuel level "FULL"
    When I check out the booking of driver "driver@sample.app" with mileage 14990 and fuel level "FULL"
    Then The booking operation fails with "The check-out mileage cannot be lower than the check-in mileage"
    And The booking of driver "driver@sample.app" has stored status "ACTIVE"
    And The booking of driver "driver@sample.app" has 0 "DEPOSIT_RELEASE" payments with status "SUCCEEDED"

  # Check-out comparison

  Scenario Outline: The driver compares the check-in and the check-out
    Given I act as the user "driver@sample.app"
    And I check in the booking of driver "driver@sample.app" with mileage 15000 and fuel level "<checkInFuel>"
    And I check out the booking of driver "driver@sample.app" with mileage 15350 and fuel level "<checkOutFuel>"
    When I compare the inspections of the booking of driver "driver@sample.app"
    Then The booking operation succeeds
    And The comparison shows mileage 15000 to 15350, a distance of 350 km
    And The comparison shows fuel level "<checkInFuel>" to "<checkOutFuel>" and fuel lower "<lower>"
    And The comparison shows the check-in and check-out photos of the 5 positions side by side

    Examples:
      | checkInFuel | checkOutFuel | lower |
      | FULL        | HALF         | true  |
      | HALF        | HALF         | false |
      | HALF        | FULL         | false |

  Scenario: The comparison includes the damage reported at check-in
    Given I act as the user "driver@sample.app"
    And I check in the booking of driver "driver@sample.app" with mileage 15000 and fuel level "FULL", a damage photo of position "REAR" and notes "Scratch on the rear bumper"
    And I check out the booking of driver "driver@sample.app" with mileage 15350 and fuel level "FULL"
    When I compare the inspections of the booking of driver "driver@sample.app"
    Then The booking operation succeeds
    And The comparison shows 1 check-in damage photos and damage notes "Scratch on the rear bumper"

  Scenario: An admin can compare the inspections of any booking
    Given I act as the user "driver@sample.app"
    And I check in the booking of driver "driver@sample.app" with mileage 15000 and fuel level "FULL"
    And I check out the booking of driver "driver@sample.app" with mileage 15350 and fuel level "FULL"
    And I act as the user "admin@sample.app"
    When I compare the inspections of the booking of driver "driver@sample.app"
    Then The booking operation succeeds
    And The comparison shows mileage 15000 to 15350, a distance of 350 km

  Scenario: The inspections cannot be compared before the check-out
    Given I act as the user "driver@sample.app"
    And I check in the booking of driver "driver@sample.app" with mileage 15000 and fuel level "FULL"
    When I compare the inspections of the booking of driver "driver@sample.app"
    Then The booking operation fails with "The booking has no check-out"

  Scenario: A driver cannot compare another driver's inspections
    Given I act as the user "driver@sample.app"
    And I check in the booking of driver "driver@sample.app" with mileage 15000 and fuel level "FULL"
    And I check out the booking of driver "driver@sample.app" with mileage 15350 and fuel level "FULL"
    And I act as the user "other@sample.app"
    When I compare the inspections of the booking of driver "driver@sample.app"
    Then The booking operation fails with "Booking not found"

  Scenario: An anonymous user cannot compare inspections
    When I compare the inspections of the booking of driver "driver@sample.app"
    Then The booking operation requires authentication
