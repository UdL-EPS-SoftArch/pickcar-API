Feature: Booking payment flow
  In order not to lose a vehicle while I pay, nor keep it forever if I do not
  As a driver
  I want my booking to hold the vehicle until its payment hold expires, and payment failures to be handled safely

  Background:
    Given There is a registered user with email "owner@sample.app" and password "password"
    And There is a registered user with email "driver@sample.app" and password "password"
    And There is a registered user with email "other@sample.app" and password "password"
    And There is a driver profile for user "driver@sample.app" with status "APPROVED"
    And There is a driver profile for user "other@sample.app" with status "APPROVED"
    And There is a company with CIF "B78000001" owned by "owner@sample.app" with status "APPROVED"
    And There is a vehicle with plate "7878AAA" for company "B78000001" with status "ACTIVE"
    And I act as the user "driver@sample.app"
    And I start a booking of vehicle "7878AAA" for driver "driver@sample.app" starting in 10 days for 2 days
    And The booking operation succeeds

  # Temporary hold while paying

  Scenario: A started booking holds the vehicle while the driver pays
    Then The booking of driver "driver@sample.app" is held pending payment
    And The vehicle "7878AAA" is not available for the period of the booking of driver "driver@sample.app"
    When I act as the user "other@sample.app"
    And I start a booking of vehicle "7878AAA" for driver "other@sample.app" starting in 10 days for 2 days
    Then The booking operation fails with "The vehicle is not available for the requested period"

  Scenario: A booking paid within its hold is confirmed and no longer expires
    When I pay 20691 for the booking of driver "driver@sample.app" with payment method "pm_card_visa" and idempotency key "key-1"
    And I confirm the booking of driver "driver@sample.app" with payment method "pm_card_visa"
    And The hold of the booking of driver "driver@sample.app" expired 1 minutes ago
    And The booking expiry job runs
    Then The booking of driver "driver@sample.app" has stored status "CONFIRMED"
    And The vehicle "7878AAA" is not available for the period of the booking of driver "driver@sample.app"

  Scenario: A booking whose hold has passed cannot be paid, even before the expiry job runs
    Given The hold of the booking of driver "driver@sample.app" expired 1 minutes ago
    When I pay 20691 for the booking of driver "driver@sample.app" with payment method "pm_card_visa" and idempotency key "key-1"
    Then The payment operation fails with "The payment hold of this booking has expired"
    And The booking of driver "driver@sample.app" has 0 "CHARGE" payments with status "SUCCEEDED"

  Scenario: A booking whose hold has passed cannot hold a deposit
    Given The hold of the booking of driver "driver@sample.app" expired 1 minutes ago
    When I authorize a deposit of 20000 for the booking of driver "driver@sample.app" with payment method "pm_card_visa"
    Then The payment operation fails with "The payment hold of this booking has expired"

  Scenario: An expired booking frees the vehicle and can no longer be paid
    Given The hold of the booking of driver "driver@sample.app" expired 1 minutes ago
    And The booking expiry job runs
    Then The booking of driver "driver@sample.app" has stored status "EXPIRED"
    And The vehicle "7878AAA" is available for the period of the booking of driver "driver@sample.app"
    When I pay 20691 for the booking of driver "driver@sample.app" with payment method "pm_card_visa" and idempotency key "key-1"
    Then The payment operation fails with "Only PENDING_PAYMENT bookings can be paid"

  # Payment failures

  Scenario: A declined card keeps the booking pending and the vehicle held
    When I pay 20691 for the booking of driver "driver@sample.app" with payment method "pm_card_declined" and idempotency key "key-1"
    Then The resulting payment has type "CHARGE", status "FAILED" and amount 20691
    And The booking of driver "driver@sample.app" is held pending payment
    And The vehicle "7878AAA" is not available for the period of the booking of driver "driver@sample.app"

  Scenario: A driver whose card is declined until the hold passes loses the booking
    When I pay 20691 for the booking of driver "driver@sample.app" with payment method "pm_card_declined" and idempotency key "key-1"
    And The hold of the booking of driver "driver@sample.app" expired 1 minutes ago
    And The booking expiry job runs
    Then The booking of driver "driver@sample.app" has stored status "EXPIRED"
    And The vehicle "7878AAA" is available for the period of the booking of driver "driver@sample.app"

  Scenario: A failed deposit hold keeps the booking pending and can be retried with another card
    When I authorize a deposit of 20000 for the booking of driver "driver@sample.app" with payment method "pm_card_declined"
    Then The resulting payment has type "DEPOSIT_HOLD", status "FAILED" and amount 20000
    And The booking of driver "driver@sample.app" is held pending payment
    When I authorize a deposit of 20000 for the booking of driver "driver@sample.app" with payment method "pm_card_visa"
    Then The resulting payment has type "DEPOSIT_HOLD", status "SUCCEEDED" and amount 20000
    And The booking of driver "driver@sample.app" has 1 "DEPOSIT_HOLD" payments with status "FAILED"
    And The booking of driver "driver@sample.app" has 1 "DEPOSIT_HOLD" payments with status "SUCCEEDED"

  Scenario: A duplicate submission after the hold has passed returns the original charge
    When I pay 20691 for the booking of driver "driver@sample.app" with payment method "pm_card_visa" and idempotency key "key-1"
    And The hold of the booking of driver "driver@sample.app" expired 1 minutes ago
    And I pay 20691 for the booking of driver "driver@sample.app" with payment method "pm_card_visa" and idempotency key "key-1"
    Then The payment operation succeeds
    And Both submissions returned the same payment
    And The booking of driver "driver@sample.app" has 1 "CHARGE" payments with status "SUCCEEDED"
