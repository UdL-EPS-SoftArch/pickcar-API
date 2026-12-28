Feature: Notifications along a rental
  In order to know the state of my rental and of my deposit
  As a driver
  I want to be notified when my booking is paid, about to start or to end, and when my deposit is kept or released

  Background:
    Given There is a registered user with email "owner@sample.app" and password "password"
    And There is a registered user with email "driver@sample.app" and password "password"
    And There is a registered admin with email "admin@sample.app" and password "password"
    And There is a company with CIF "B16100001" owned by "owner@sample.app" with status "APPROVED"
    And There is a vehicle with plate "1610AAA" for company "B16100001" with status "ACTIVE"
    And There is a booking of vehicle "1610AAA" by driver "driver@sample.app"
    And I act as the user "driver@sample.app"

  # Booking confirmation

  Scenario: The confirmation is sent once the booking is paid and confirmed
    When I pay 20691 for the booking of driver "driver@sample.app" with payment method "pm_card_visa" and idempotency key "key-161"
    And I confirm the booking of driver "driver@sample.app" with payment method "pm_card_visa"
    Then The booking operation succeeds
    And "driver@sample.app" has received "BOOKING_CONFIRMED" by "EMAIL, PUSH"
    And The "BOOKING_CONFIRMED" notifications of "driver@sample.app" have "plate" "1610AAA"

  Scenario: The confirmation is not sent if the payment fails
    When I pay 20691 for the booking of driver "driver@sample.app" with payment method "pm_card_declined" and idempotency key "key-161"
    Then The resulting payment has type "CHARGE", status "FAILED" and amount 20691
    And "driver@sample.app" has received "BOOKING_CONFIRMED" by ""
    And "owner@sample.app" has received "BOOKING_RECEIVED" by ""

  # 24h reminder: its timing and the statuses it is sent for are in NotificationScheduler.feature

  Scenario: A booking confirmed less than 24 hours before the pickup is reminded once
    Given The pickup of the booking of driver "driver@sample.app" is in 5 hours
    When The notification scheduler runs
    Then "driver@sample.app" has received "REMINDER_24H" by ""
    When I act as the user "driver@sample.app"
    And I confirm the booking of driver "driver@sample.app" with payment method "pm_card_visa"
    And The notification scheduler runs
    And The notification scheduler runs
    Then "driver@sample.app" has received "REMINDER_24H" by "EMAIL, PUSH"

  Scenario: A booking cancelled before its reminder is not reminded
    Given The booking of driver "driver@sample.app" is confirmed with a total of 10000 cents and pickup in 23 hours
    When I cancel the booking of driver "driver@sample.app"
    And The notification scheduler runs
    Then "driver@sample.app" has received "BOOKING_CANCELLED" by "EMAIL, PUSH"
    And "driver@sample.app" has received "REMINDER_24H" by ""

  # Return notice and deposit, from the check-in to the settlement

  Scenario: A vehicle returned early gets no return notice, and its deposit is released
    Given The booking of driver "driver@sample.app" is confirmed for pickup today
    And The booking of driver "driver@sample.app" has a succeeded "DEPOSIT_HOLD" payment of 30000
    And I check in the booking of driver "driver@sample.app" with mileage 15000 and fuel level "FULL"
    And The booking of driver "driver@sample.app" is "ACTIVE" with return in 115 minutes
    When I check out the booking of driver "driver@sample.app" with mileage 15350 and fuel level "FULL"
    Then The booking operation succeeds
    And "driver@sample.app" has received "DEPOSIT_RELEASED" by "EMAIL, PUSH"
    And The "DEPOSIT_RELEASED" notifications of "driver@sample.app" have "amountCents" "30000"
    And "driver@sample.app" has received "DEPOSIT_RETAINED" by ""
    When The notification scheduler runs
    Then "driver@sample.app" has received "RETURN_NOTICE" by ""

  Scenario: A deposit retained at check-out is notified once with its date, and then what is released of it
    Given The booking of driver "driver@sample.app" is confirmed for pickup today
    And The booking of driver "driver@sample.app" has a succeeded "DEPOSIT_HOLD" payment of 30000
    And I check in the booking of driver "driver@sample.app" with mileage 15000 and fuel level "FULL"
    And The booking of driver "driver@sample.app" has a "DAMAGE" incident reported by "owner@sample.app"
    And The booking of driver "driver@sample.app" has a "LATE_RETURN" incident reported by "owner@sample.app"
    When I check out the booking of driver "driver@sample.app" with mileage 15350 and fuel level "FULL"
    Then The booking operation succeeds
    And "driver@sample.app" has received "DEPOSIT_RETAINED" by "EMAIL, PUSH"
    And The "DEPOSIT_RETAINED" notifications of "driver@sample.app" have "amountCents" "30000"
    And The "DEPOSIT_RETAINED" notifications of "driver@sample.app" have the current date as "retainedAt"
    And "owner@sample.app" has received "DEPOSIT_RETAINED" by ""
    And "driver@sample.app" has received "DEPOSIT_RELEASED" by ""
    Given The "DAMAGE" incident of the booking of driver "driver@sample.app" is under review
    And The "LATE_RETURN" incident of the booking of driver "driver@sample.app" is under review
    And I act as the user "admin@sample.app"
    When I resolve the "DAMAGE" incident of the booking of driver "driver@sample.app" as admin "admin@sample.app" with deduction 5000 and resolution "Repair of the door"
    Then "driver@sample.app" has received "DEPOSIT_RETAINED" by "EMAIL, PUSH"
    And "driver@sample.app" has received "DEPOSIT_RELEASED" by ""
    When I resolve the "LATE_RETURN" incident of the booking of driver "driver@sample.app" as admin "admin@sample.app" with deduction 0 and resolution "On time"
    Then "driver@sample.app" has received "DEPOSIT_RELEASED" by "EMAIL, PUSH"
    And The "DEPOSIT_RELEASED" notifications of "driver@sample.app" have "amountCents" "25000"

  Scenario: Without a deposit held there is nothing to retain
    Given The booking of driver "driver@sample.app" is confirmed for pickup today
    And I check in the booking of driver "driver@sample.app" with mileage 15000 and fuel level "FULL"
    And The booking of driver "driver@sample.app" has a "DAMAGE" incident reported by "owner@sample.app"
    When I check out the booking of driver "driver@sample.app" with mileage 15350 and fuel level "FULL"
    Then The booking operation succeeds
    And "driver@sample.app" has received "DEPOSIT_RETAINED" by ""
