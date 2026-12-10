Feature: Cancellation settlement
  In order to get my money back and my deposit freed when a booking is cancelled
  As a driver or a rental company
  I want every cancellation to record who, when and the refund, refund the charge and release the deposit hold

  Background:
    Given There is a registered user with email "owner@sample.app" and password "password"
    And There is a registered user with email "driver@sample.app" and password "password"
    And There is a registered user with email "other@sample.app" and password "password"
    And There is a registered admin with email "admin@sample.app" and password "password"
    And There is a company with CIF "B90000001" owned by "owner@sample.app" with status "APPROVED"
    And There is a vehicle with plate "9090AAA" for company "B90000001" with status "ACTIVE"
    And There is a booking of vehicle "9090AAA" by driver "driver@sample.app"

  # Cancellation through the API (PATCH /bookings/{id})

  Scenario Outline: A driver cancels a paid booking through the API and is refunded by policy
    Given The booking of driver "driver@sample.app" is confirmed with a total of 10000 cents and pickup in <hours> hours
    And The booking of driver "driver@sample.app" has cancellation policy "<policy>"
    And The booking of driver "driver@sample.app" has a succeeded "CHARGE" payment of 10000
    And The booking of driver "driver@sample.app" has a succeeded "DEPOSIT_HOLD" payment of 30000
    And I login as "driver@sample.app" with password "password"
    When I change the status of the booking of driver "driver@sample.app" to "CANCELLED"
    Then The response code is 200
    And The booking of driver "driver@sample.app" was cancelled by "driver@sample.app" with a refund of <refund> cents
    And The booking of driver "driver@sample.app" has <refunds> "REFUND" payments with status "SUCCEEDED"
    And The booking of driver "driver@sample.app" was refunded <refund> cents
    And The booking of driver "driver@sample.app" has 1 "DEPOSIT_RELEASE" payments with status "SUCCEEDED"

    Examples:
      | policy   | hours | refund | refunds |
      | FLEXIBLE | 48    | 10000  | 1       |
      | STRICT   | 72    | 5000   | 1       |
      | FLEXIBLE | 12    | 0      | 0       |

  Scenario: A driver cancels an unpaid pending booking through the API without moving money
    Given I login as "driver@sample.app" with password "password"
    When I change the status of the booking of driver "driver@sample.app" to "CANCELLED"
    Then The response code is 200
    And The booking of driver "driver@sample.app" was cancelled by "driver@sample.app" with a refund of 0 cents
    And The booking of driver "driver@sample.app" has 0 "REFUND" payments with status "SUCCEEDED"
    And The booking of driver "driver@sample.app" has 0 "DEPOSIT_RELEASE" payments with status "SUCCEEDED"

  Scenario: A confirmed booking that was never charged records its refund but creates no refund payment
    Given The booking of driver "driver@sample.app" is confirmed with a total of 10000 cents and pickup in 48 hours
    And The booking of driver "driver@sample.app" has cancellation policy "FLEXIBLE"
    And I login as "driver@sample.app" with password "password"
    When I change the status of the booking of driver "driver@sample.app" to "CANCELLED"
    Then The response code is 200
    And The booking of driver "driver@sample.app" was cancelled by "driver@sample.app" with a refund of 10000 cents
    And The booking of driver "driver@sample.app" has 0 "REFUND" payments with status "SUCCEEDED"

  Scenario: The refund never exceeds what is left of the charge
    Given The booking of driver "driver@sample.app" is confirmed with a total of 10000 cents and pickup in 48 hours
    And The booking of driver "driver@sample.app" has cancellation policy "FLEXIBLE"
    And The booking of driver "driver@sample.app" has a succeeded "CHARGE" payment of 10000
    And The booking of driver "driver@sample.app" has a succeeded "REFUND" payment of 3000
    And I login as "driver@sample.app" with password "password"
    When I change the status of the booking of driver "driver@sample.app" to "CANCELLED"
    Then The response code is 200
    And The booking of driver "driver@sample.app" has 2 "REFUND" payments with status "SUCCEEDED"
    And The booking of driver "driver@sample.app" was refunded 10000 cents

  Scenario: A captured deposit is not released on cancellation
    Given The booking of driver "driver@sample.app" is confirmed with a total of 10000 cents and pickup in 48 hours
    And The booking of driver "driver@sample.app" has a succeeded "DEPOSIT_HOLD" payment of 30000
    And The booking of driver "driver@sample.app" has a succeeded "DEPOSIT_CAPTURE" payment of 30000
    And I login as "driver@sample.app" with password "password"
    When I change the status of the booking of driver "driver@sample.app" to "CANCELLED"
    Then The response code is 200
    And The booking of driver "driver@sample.app" has 0 "DEPOSIT_RELEASE" payments with status "SUCCEEDED"

  Scenario: An admin cancels a driver's booking through the API
    Given The booking of driver "driver@sample.app" is confirmed with a total of 10000 cents and pickup in 48 hours
    And The booking of driver "driver@sample.app" has cancellation policy "FLEXIBLE"
    And The booking of driver "driver@sample.app" has a succeeded "CHARGE" payment of 10000
    And I login as "admin@sample.app" with password "password"
    When I change the status of the booking of driver "driver@sample.app" to "CANCELLED"
    Then The response code is 200
    And The booking of driver "driver@sample.app" was cancelled by "admin@sample.app" with a refund of 10000 cents
    And The booking of driver "driver@sample.app" was refunded 10000 cents

  Scenario: Another driver cannot cancel the booking through the API
    Given The booking of driver "driver@sample.app" has a succeeded "DEPOSIT_HOLD" payment of 30000
    And I login as "other@sample.app" with password "password"
    When I change the status of the booking of driver "driver@sample.app" to "CANCELLED"
    Then The response code is 404
    And The booking of driver "driver@sample.app" has stored status "PENDING_PAYMENT"
    And The booking of driver "driver@sample.app" has 0 "DEPOSIT_RELEASE" payments with status "SUCCEEDED"

  Scenario: An active booking cannot be cancelled and keeps its deposit hold
    Given The booking of driver "driver@sample.app" has status "ACTIVE"
    And The booking of driver "driver@sample.app" has a succeeded "DEPOSIT_HOLD" payment of 30000
    And I login as "driver@sample.app" with password "password"
    When I change the status of the booking of driver "driver@sample.app" to "CANCELLED"
    Then The response code is 400
    And The error message is "Invalid status transition: ACTIVE -> CANCELLED"
    And The booking of driver "driver@sample.app" has 0 "DEPOSIT_RELEASE" payments with status "SUCCEEDED"

  Scenario: A cancellation cannot be made without logging in
    Given I'm not logged in
    When I change the status of the booking of driver "driver@sample.app" to "CANCELLED"
    Then The response code is 401
    And The booking of driver "driver@sample.app" has stored status "PENDING_PAYMENT"

  # Cancellation through the services (#86)

  Scenario: A driver cancellation through the booking service refunds and releases the deposit
    Given The booking of driver "driver@sample.app" is confirmed with a total of 10000 cents and pickup in 72 hours
    And The booking of driver "driver@sample.app" has cancellation policy "STRICT"
    And The booking of driver "driver@sample.app" has a succeeded "CHARGE" payment of 10000
    And The booking of driver "driver@sample.app" has a succeeded "DEPOSIT_HOLD" payment of 30000
    And I act as the user "driver@sample.app"
    When I cancel the booking of driver "driver@sample.app" with reason "Change of plans"
    Then The booking operation succeeds
    And The booking of driver "driver@sample.app" was refunded 5000 cents
    And The booking of driver "driver@sample.app" has 1 "DEPOSIT_RELEASE" payments with status "SUCCEEDED"

  Scenario: A company cancellation refunds the whole charge and releases the deposit
    Given The booking of driver "driver@sample.app" is confirmed with a total of 10000 cents and pickup in 2 hours
    And The booking of driver "driver@sample.app" has cancellation policy "STRICT"
    And The booking of driver "driver@sample.app" has a succeeded "CHARGE" payment of 10000
    And The booking of driver "driver@sample.app" has a succeeded "DEPOSIT_HOLD" payment of 30000
    And I act as the user "owner@sample.app"
    When The company cancels the booking of driver "driver@sample.app" with reason "Vehicle damaged"
    Then The booking operation succeeds
    And The booking of driver "driver@sample.app" was cancelled by "owner@sample.app" with a refund of 10000 cents
    And The booking of driver "driver@sample.app" was refunded 10000 cents
    And The booking of driver "driver@sample.app" has 1 "DEPOSIT_RELEASE" payments with status "SUCCEEDED"
