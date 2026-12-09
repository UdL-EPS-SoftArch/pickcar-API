Feature: Payment service
  In order to pay for a booking without being charged twice
  As a driver
  I want my charges, deposit holds and refunds to be processed once, even if I submit them again

  Background:
    Given There is a registered user with email "owner@sample.app" and password "password"
    And There is a registered user with email "driver@sample.app" and password "password"
    And There is a registered user with email "other@sample.app" and password "password"
    And There is a company with CIF "B72000001" owned by "owner@sample.app" with status "APPROVED"
    And There is a vehicle with plate "7272AAA" for company "B72000001" with status "ACTIVE"
    And There is a booking of vehicle "7272AAA" by driver "driver@sample.app"

  # processPayment

  Scenario: A driver pays their pending booking
    Given I act as the user "driver@sample.app"
    When I pay 20691 for the booking of driver "driver@sample.app" with payment method "pm_card_visa" and idempotency key "key-1"
    Then The payment operation succeeds
    And The resulting payment has type "CHARGE", status "SUCCEEDED" and amount 20691

  Scenario: A declined card leaves a failed charge
    Given I act as the user "driver@sample.app"
    When I pay 20691 for the booking of driver "driver@sample.app" with payment method "pm_card_declined" and idempotency key "key-1"
    Then The payment operation succeeds
    And The resulting payment has type "CHARGE", status "FAILED" and amount 20691

  Scenario: Submitting the same payment twice charges only once
    Given I act as the user "driver@sample.app"
    When I pay 20691 for the booking of driver "driver@sample.app" with payment method "pm_card_visa" and idempotency key "key-1"
    And I pay 20691 for the booking of driver "driver@sample.app" with payment method "pm_card_visa" and idempotency key "key-1"
    Then The payment operation succeeds
    And Both submissions returned the same payment
    And The booking of driver "driver@sample.app" has 1 "CHARGE" payments with status "SUCCEEDED"

  Scenario: An idempotency key cannot be reused for a different payment
    Given I act as the user "driver@sample.app"
    When I pay 20691 for the booking of driver "driver@sample.app" with payment method "pm_card_visa" and idempotency key "key-1"
    And I pay 100 for the booking of driver "driver@sample.app" with payment method "pm_card_visa" and idempotency key "key-1"
    Then The payment operation fails with "The idempotency key has already been used for a different payment"

  Scenario: A paid booking is not charged again with a new idempotency key
    Given I act as the user "driver@sample.app"
    When I pay 20691 for the booking of driver "driver@sample.app" with payment method "pm_card_visa" and idempotency key "key-1"
    And I pay 20691 for the booking of driver "driver@sample.app" with payment method "pm_card_visa" and idempotency key "key-2"
    Then The payment operation succeeds
    And Both submissions returned the same payment
    And The booking of driver "driver@sample.app" has 1 "CHARGE" payments with status "SUCCEEDED"

  Scenario: A driver can retry a declined payment with a new idempotency key
    Given I act as the user "driver@sample.app"
    When I pay 20691 for the booking of driver "driver@sample.app" with payment method "pm_card_declined" and idempotency key "key-1"
    And I pay 20691 for the booking of driver "driver@sample.app" with payment method "pm_card_visa" and idempotency key "key-2"
    Then The resulting payment has type "CHARGE", status "SUCCEEDED" and amount 20691
    And The booking of driver "driver@sample.app" has 1 "CHARGE" payments with status "FAILED"

  Scenario Outline: A payment with invalid data is rejected
    Given I act as the user "driver@sample.app"
    When I pay <amount> for the booking of driver "driver@sample.app" with payment method "<method>" and idempotency key "key-1"
    Then The payment operation fails with "<message>"

    Examples:
      | amount | method       | message                       |
      | 0      | pm_card_visa | The amount must be positive   |
      | 20691  |              | A payment method is required  |

  Scenario: A booking that is not pending payment cannot be charged
    Given The booking of driver "driver@sample.app" has status "CANCELLED"
    And I act as the user "driver@sample.app"
    When I pay 20691 for the booking of driver "driver@sample.app" with payment method "pm_card_visa" and idempotency key "key-1"
    Then The payment operation fails with "Only PENDING_PAYMENT bookings can be paid"

  Scenario: A driver cannot pay another driver's booking
    Given I act as the user "other@sample.app"
    When I pay 20691 for the booking of driver "driver@sample.app" with payment method "pm_card_visa" and idempotency key "key-1"
    Then The payment operation fails with "Booking not found"

  Scenario: A payment cannot be made without authentication
    When I pay 20691 for the booking of driver "driver@sample.app" with payment method "pm_card_visa" and idempotency key "key-1"
    Then The payment operation requires authentication

  # authorizeDeposit

  Scenario: Authorizing the deposit twice holds it only once
    Given I act as the user "driver@sample.app"
    When I authorize a deposit of 20000 for the booking of driver "driver@sample.app" with payment method "pm_card_visa"
    And I authorize a deposit of 20000 for the booking of driver "driver@sample.app" with payment method "pm_card_visa"
    Then The payment operation succeeds
    And Both submissions returned the same payment
    And The resulting payment has type "DEPOSIT_HOLD", status "SUCCEEDED" and amount 20000
    And The booking of driver "driver@sample.app" has 1 "DEPOSIT_HOLD" payments with status "SUCCEEDED"

  Scenario: A declined card cannot hold the deposit
    Given I act as the user "driver@sample.app"
    When I authorize a deposit of 20000 for the booking of driver "driver@sample.app" with payment method "pm_card_declined"
    Then The resulting payment has type "DEPOSIT_HOLD", status "FAILED" and amount 20000

  # captureDepositHold / releaseDepositHold

  Scenario: An admin captures the deposit hold
    Given The booking of driver "driver@sample.app" has a succeeded "DEPOSIT_HOLD" payment of 20000
    And I am authenticated as an ADMIN
    When I capture the deposit hold of the booking of driver "driver@sample.app"
    Then The payment operation succeeds
    And The resulting payment has type "DEPOSIT_CAPTURE", status "SUCCEEDED" and amount 20000

  Scenario: A driver cannot capture a deposit hold
    Given The booking of driver "driver@sample.app" has a succeeded "DEPOSIT_HOLD" payment of 20000
    And I act as the user "driver@sample.app"
    When I capture the deposit hold of the booking of driver "driver@sample.app"
    Then The payment operation is denied

  Scenario: Releasing the deposit hold twice releases it only once
    Given The booking of driver "driver@sample.app" has a succeeded "DEPOSIT_HOLD" payment of 20000
    And I act as the user "driver@sample.app"
    When I release the deposit hold of the booking of driver "driver@sample.app"
    And I release the deposit hold of the booking of driver "driver@sample.app"
    Then The payment operation succeeds
    And Both submissions returned the same payment
    And The booking of driver "driver@sample.app" has 1 "DEPOSIT_RELEASE" payments with status "SUCCEEDED"

  Scenario: A released deposit hold cannot be captured
    Given The booking of driver "driver@sample.app" has a succeeded "DEPOSIT_HOLD" payment of 20000
    And The booking of driver "driver@sample.app" has a succeeded "DEPOSIT_RELEASE" payment of 20000
    And I am authenticated as an ADMIN
    When I capture the deposit hold of the booking of driver "driver@sample.app"
    Then The payment operation fails with "The deposit hold has already been released"

  Scenario: A booking without a deposit hold has nothing to release
    Given I act as the user "driver@sample.app"
    When I release the deposit hold of the booking of driver "driver@sample.app"
    Then The payment operation fails with "The booking has no authorized deposit hold"

  # refund

  Scenario: A charge can be refunded in parts up to its amount
    Given The booking of driver "driver@sample.app" has a succeeded "CHARGE" payment of 20000
    And I act as the user "driver@sample.app"
    When I refund 15000 of the charge of the booking of driver "driver@sample.app"
    Then The resulting payment has type "REFUND", status "SUCCEEDED" and amount 15000
    When I refund 6000 of the charge of the booking of driver "driver@sample.app"
    Then The payment operation fails with "The refund exceeds the amount left to refund"
    And The booking of driver "driver@sample.app" has 1 "REFUND" payments with status "SUCCEEDED"

  Scenario: Only successful charges can be refunded
    Given The booking of driver "driver@sample.app" has a succeeded "DEPOSIT_HOLD" payment of 20000
    And I act as the user "driver@sample.app"
    When I refund 1000 of the "DEPOSIT_HOLD" payment of the booking of driver "driver@sample.app"
    Then The payment operation fails with "Only successful charges can be refunded"
