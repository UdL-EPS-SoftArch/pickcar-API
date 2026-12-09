Feature: Booking happy path
  In order to rent a vehicle at a price I know in advance
  As a driver
  I want my booking to be priced per started day, paid for its total and never repriced afterwards

  Background:
    Given There is a registered user with email "owner@sample.app" and password "password"
    And There is a registered user with email "driver@sample.app" and password "password"
    And There is a registered user with email "other@sample.app" and password "password"
    And There is a registered admin with email "admin@sample.app" and password "password"
    And There is a driver profile for user "driver@sample.app" with status "APPROVED"
    And There is a driver profile for user "other@sample.app" with status "APPROVED"
    And There is a company with CIF "B75000001" owned by "owner@sample.app" with status "APPROVED"
    And There is a vehicle with plate "7575AAA" for company "B75000001" with status "ACTIVE"

  # Price breakdown

  Scenario: A booking without extras is charged per day plus taxes
    Given I act as the user "driver@sample.app"
    When I start a booking of vehicle "7575AAA" for driver "driver@sample.app" starting in 10 days for 2 days
    Then The booking operation succeeds
    And The started booking has daily price 8000, extras 0, taxes 3360 and total 19360 with deposit 20000

  Scenario Outline: A partial day is charged as a whole day
    Given I act as the user "driver@sample.app"
    When I start a booking of vehicle "7575AAA" for driver "driver@sample.app" starting in 10 days for <days> days and <hours> hours
    Then The booking operation succeeds
    And The started booking has daily price 8000, extras 0, taxes <taxes> and total <total> with deposit 20000

    Examples:
      | days | hours | taxes | total |
      | 0    | 5     | 1680  | 9680  |
      | 1    | 23    | 3360  | 19360 |
      | 2    | 3     | 5040  | 29040 |

  Scenario: A partial day with extras charges the extras once
    Given I act as the user "driver@sample.app"
    When I start a booking of vehicle "7575AAA" for driver "driver@sample.app" starting in 10 days for 2 days and 1 hours with extras:
      | name | priceCents | quantity |
      | GPS  | 500        | 1        |
    Then The booking operation succeeds
    And The started booking has daily price 8000, extras 500, taxes 5145 and total 29645 with deposit 20000

  # Successful booking with payment

  Scenario: A driver books, pays the total, holds the deposit and confirms
    Given I act as the user "driver@sample.app"
    When I start a booking of vehicle "7575AAA" for driver "driver@sample.app" starting in 10 days for 2 days with extras:
      | name       | priceCents | quantity |
      | GPS        | 500        | 1        |
      | Child seat | 300        | 2        |
    Then The booking operation succeeds
    When I pay 20691 for the booking of driver "driver@sample.app" with payment method "pm_card_visa" and idempotency key "key-75"
    Then The resulting payment has type "CHARGE", status "SUCCEEDED" and amount 20691
    When I authorize a deposit of 20000 for the booking of driver "driver@sample.app" with payment method "pm_card_visa"
    Then The resulting payment has type "DEPOSIT_HOLD", status "SUCCEEDED" and amount 20000
    When I confirm the booking of driver "driver@sample.app" with payment method "pm_card_visa"
    Then The booking operation succeeds
    And The booking of driver "driver@sample.app" has stored status "CONFIRMED"
    And The booking of driver "driver@sample.app" was charged its total and holds its deposit

  # Price immutability

  Scenario: A booking keeps its price when the vehicle price changes, new bookings use the new one
    Given I act as the user "driver@sample.app"
    And I start a booking of vehicle "7575AAA" for driver "driver@sample.app" starting in 10 days for 2 days with extras:
      | name | priceCents | quantity |
      | GPS  | 500        | 1        |
    And I login as "owner@sample.app" with password "password"
    When I change the price of the vehicle "7575AAA" to 12000 per day with a deposit of 50000
    Then The response code is 200
    And The booking of driver "driver@sample.app" has daily price 8000, extras 500, taxes 3465 and total 19965 with deposit 20000
    Given I act as the user "other@sample.app"
    When I start a booking of vehicle "7575AAA" for driver "other@sample.app" starting in 20 days for 2 days
    Then The booking operation succeeds
    And The started booking has daily price 12000, extras 0, taxes 5040 and total 29040 with deposit 50000

  Scenario: The price of a confirmed booking cannot be edited through the API
    Given I act as the user "driver@sample.app"
    And I start a booking of vehicle "7575AAA" for driver "driver@sample.app" starting in 10 days for 2 days
    And I pay 19360 for the booking of driver "driver@sample.app" with payment method "pm_card_visa" and idempotency key "key-75"
    And I confirm the booking of driver "driver@sample.app" with payment method "pm_card_visa"
    And I login as "admin@sample.app" with password "password"
    When I try to set the price of the booking of driver "driver@sample.app" to daily price 1, taxes 0, total 1 and deposit 1
    Then The response code is 200
    And The booking of driver "driver@sample.app" has daily price 8000, extras 0, taxes 3360 and total 19360 with deposit 20000
    And The booking of driver "driver@sample.app" has stored status "CONFIRMED"
