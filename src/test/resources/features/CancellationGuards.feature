Feature: Cancellation guards
  In order to trust that a booking is cancelled only when it should and refunded only once
  As a driver, a rental company or an admin
  I want unpaid bookings cancelled without refund, late or foreign cancellations rejected and repeated cancellations ignored

  Background:
    Given There is a registered user with email "owner@sample.app" and password "password"
    And There is a registered user with email "driver@sample.app" and password "password"
    And There is a registered user with email "other@sample.app" and password "password"
    And There is a registered admin with email "admin@sample.app" and password "password"
    And There is a company with CIF "B97000001" owned by "owner@sample.app" with status "APPROVED"
    And There is a vehicle with plate "9797AAA" for company "B97000001" with status "ACTIVE"
    And There is a booking of vehicle "9797AAA" by driver "driver@sample.app"

  # Cancelling a PENDING_PAYMENT booking

  Scenario: A driver cancels an unpaid booking with no refund whatever its policy and frees the vehicle
    Given The booking of driver "driver@sample.app" has cancellation policy "FLEXIBLE"
    And I login as "driver@sample.app" with password "password"
    When I change the status of the booking of driver "driver@sample.app" to "CANCELLED"
    Then The response code is 200
    And The booking of driver "driver@sample.app" was cancelled by "driver@sample.app" with a refund of 0 cents
    And The booking of driver "driver@sample.app" has 0 "REFUND" payments with status "SUCCEEDED"
    And The vehicle "9797AAA" is available for the period of the booking of driver "driver@sample.app"
    And The driver "driver@sample.app" receives a cancellation email containing "This cancellation has no refund"

  Scenario: Cancelling an unpaid booking releases a deposit already authorized
    Given The booking of driver "driver@sample.app" has a succeeded "DEPOSIT_HOLD" payment of 30000
    And I login as "driver@sample.app" with password "password"
    When I change the status of the booking of driver "driver@sample.app" to "CANCELLED"
    Then The response code is 200
    And The booking of driver "driver@sample.app" has 1 "DEPOSIT_RELEASE" payments with status "SUCCEEDED"
    And The booking of driver "driver@sample.app" has 0 "REFUND" payments with status "SUCCEEDED"

  Scenario: An unpaid booking whose hold has passed can be cancelled before the expiry job runs
    Given The hold of the booking of driver "driver@sample.app" expired 5 minutes ago
    And I login as "driver@sample.app" with password "password"
    When I change the status of the booking of driver "driver@sample.app" to "CANCELLED"
    Then The response code is 200
    When The booking expiry job runs
    Then The booking of driver "driver@sample.app" has stored status "CANCELLED"

  # Cancellations not allowed (ACTIVE, COMPLETED, CANCELLED, EXPIRED)

  Scenario Outline: A booking that is <status> cannot be cancelled through the API and no money moves
    Given The booking of driver "driver@sample.app" has status "<status>"
    And The booking of driver "driver@sample.app" has a succeeded "CHARGE" payment of 10000
    And The booking of driver "driver@sample.app" has a succeeded "DEPOSIT_HOLD" payment of 30000
    And I login as "<user>" with password "password"
    When I change the status of the booking of driver "driver@sample.app" to "CANCELLED"
    Then The response code is 400
    And The error message is "Invalid status transition: <status> -> CANCELLED"
    And The booking of driver "driver@sample.app" has stored status "<status>"
    And The booking of driver "driver@sample.app" has no cancellation recorded
    And The booking of driver "driver@sample.app" has 0 "REFUND" payments with status "SUCCEEDED"
    And The booking of driver "driver@sample.app" has 0 "DEPOSIT_RELEASE" payments with status "SUCCEEDED"
    And There is no audit entry "CANCEL" for the booking of driver "driver@sample.app"

    Examples:
      | status    | user              |
      | ACTIVE    | driver@sample.app |
      | COMPLETED | driver@sample.app |
      | EXPIRED   | driver@sample.app |
      | ACTIVE    | admin@sample.app  |
      | COMPLETED | admin@sample.app  |

  Scenario Outline: The company cannot cancel a booking that is <status>
    Given The booking of driver "driver@sample.app" has status "<status>"
    And I act as the user "owner@sample.app"
    When The company cancels the booking of driver "driver@sample.app" with reason "Vehicle damaged"
    Then The booking operation fails with "A company can only cancel CONFIRMED bookings"
    And The booking of driver "driver@sample.app" has stored status "<status>"
    And The booking of driver "driver@sample.app" has no cancellation recorded

    Examples:
      | status    |
      | ACTIVE    |
      | COMPLETED |
      | CANCELLED |
      | EXPIRED   |

  # Access control: only the driver of the booking (or an admin) cancels it as a driver

  Scenario Outline: Someone who is not the driver cannot cancel the booking through the API
    Given The booking of driver "driver@sample.app" is confirmed with a total of 10000 cents and pickup in 48 hours
    And The booking of driver "driver@sample.app" has a succeeded "CHARGE" payment of 10000
    And I login as "<user>" with password "password"
    When I change the status of the booking of driver "driver@sample.app" to "CANCELLED"
    Then The response code is 404
    And The booking of driver "driver@sample.app" has stored status "CONFIRMED"
    And The booking of driver "driver@sample.app" has no cancellation recorded
    And The booking of driver "driver@sample.app" has 0 "REFUND" payments with status "SUCCEEDED"
    And There is no audit entry "CANCEL" for the booking of driver "driver@sample.app"

    Examples:
      | user              |
      | other@sample.app  |
      | owner@sample.app  |

  Scenario Outline: Someone who is not the driver cannot cancel the booking through the booking service
    Given The booking of driver "driver@sample.app" is confirmed with a total of 10000 cents and pickup in 48 hours
    And The booking of driver "driver@sample.app" has a succeeded "CHARGE" payment of 10000
    And I act as the user "<user>"
    When I cancel the booking of driver "driver@sample.app" with reason "Not mine"
    Then The booking operation fails with "Booking not found"
    And The booking of driver "driver@sample.app" has no cancellation recorded
    And The booking of driver "driver@sample.app" has 0 "REFUND" payments with status "SUCCEEDED"

    Examples:
      | user              |
      | other@sample.app  |
      | owner@sample.app  |

  # Idempotent cancellation: no double refund

  Scenario: Cancelling twice through the API refunds, releases, audits and emails only once
    Given The booking of driver "driver@sample.app" is confirmed with a total of 10000 cents and pickup in 48 hours
    And The booking of driver "driver@sample.app" has cancellation policy "FLEXIBLE"
    And The booking of driver "driver@sample.app" has a succeeded "CHARGE" payment of 10000
    And The booking of driver "driver@sample.app" has a succeeded "DEPOSIT_HOLD" payment of 30000
    And I login as "driver@sample.app" with password "password"
    And I change the status of the booking of driver "driver@sample.app" to "CANCELLED"
    And The response code is 200
    And I note the cancellation time of the booking of driver "driver@sample.app"
    When I change the status of the booking of driver "driver@sample.app" to "CANCELLED"
    Then The response code is 200
    And The cancellation time of the booking of driver "driver@sample.app" has not changed
    And The booking of driver "driver@sample.app" was cancelled by "driver@sample.app" with a refund of 10000 cents
    And The booking of driver "driver@sample.app" has 1 "REFUND" payments with status "SUCCEEDED"
    And The booking of driver "driver@sample.app" was refunded 10000 cents
    And The booking of driver "driver@sample.app" has 1 "DEPOSIT_RELEASE" payments with status "SUCCEEDED"
    And The booking of driver "driver@sample.app" has 1 "CANCEL" audit entries
    And The driver "driver@sample.app" receives 1 cancellation email

  Scenario: An admin cancelling a booking the driver already cancelled changes nothing
    Given The booking of driver "driver@sample.app" is confirmed with a total of 10000 cents and pickup in 72 hours
    And The booking of driver "driver@sample.app" has cancellation policy "STRICT"
    And The booking of driver "driver@sample.app" has a succeeded "CHARGE" payment of 10000
    And I login as "driver@sample.app" with password "password"
    And I change the status of the booking of driver "driver@sample.app" to "CANCELLED"
    And I login as "admin@sample.app" with password "password"
    When I change the status of the booking of driver "driver@sample.app" to "CANCELLED"
    Then The response code is 200
    And The booking of driver "driver@sample.app" was cancelled by "driver@sample.app" with a refund of 5000 cents
    And The booking of driver "driver@sample.app" was refunded 5000 cents
    And The booking of driver "driver@sample.app" has 1 "CANCEL" audit entries

  Scenario: Cancelling twice through the booking service fails the second time without refunding again
    Given The booking of driver "driver@sample.app" is confirmed with a total of 10000 cents and pickup in 48 hours
    And The booking of driver "driver@sample.app" has cancellation policy "FLEXIBLE"
    And The booking of driver "driver@sample.app" has a succeeded "CHARGE" payment of 10000
    And I act as the user "driver@sample.app"
    And I cancel the booking of driver "driver@sample.app" with reason "Change of plans"
    And The booking operation succeeds
    When I cancel the booking of driver "driver@sample.app" with reason "Change of plans"
    Then The booking operation fails with "Invalid status transition: CANCELLED -> CANCELLED"
    And The booking of driver "driver@sample.app" has 1 "REFUND" payments with status "SUCCEEDED"
    And The booking of driver "driver@sample.app" was refunded 10000 cents
    And The booking of driver "driver@sample.app" has 1 "CANCEL" audit entries
    And The driver "driver@sample.app" receives 1 cancellation email

  Scenario: The company cannot give a full refund for a booking the driver already cancelled
    Given The booking of driver "driver@sample.app" is confirmed with a total of 10000 cents and pickup in 12 hours
    And The booking of driver "driver@sample.app" has cancellation policy "FLEXIBLE"
    And The booking of driver "driver@sample.app" has a succeeded "CHARGE" payment of 10000
    And I login as "driver@sample.app" with password "password"
    And I change the status of the booking of driver "driver@sample.app" to "CANCELLED"
    And I act as the user "owner@sample.app"
    When The company cancels the booking of driver "driver@sample.app" with reason "Vehicle damaged"
    Then The booking operation fails with "A company can only cancel CONFIRMED bookings"
    And The booking of driver "driver@sample.app" was cancelled by "driver@sample.app" with a refund of 0 cents
    And The booking of driver "driver@sample.app" has 0 "REFUND" payments with status "SUCCEEDED"
    And The booking of driver "driver@sample.app" has 1 "CANCEL" audit entries
