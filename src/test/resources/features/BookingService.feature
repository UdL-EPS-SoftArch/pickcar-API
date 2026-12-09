Feature: Booking service
  In order to rent a vehicle at a fixed price
  As a driver
  I want to start, pay and cancel my bookings, and have unpaid ones expire

  Background:
    Given There is a registered user with email "owner@sample.app" and password "password"
    And There is a registered user with email "driver@sample.app" and password "password"
    And There is a registered user with email "other@sample.app" and password "password"
    And There is a driver profile for user "driver@sample.app" with status "APPROVED"
    And There is a driver profile for user "other@sample.app" with status "APPROVED"
    And There is a company with CIF "B70000001" owned by "owner@sample.app" with status "APPROVED"
    And There is a vehicle with plate "7070AAA" for company "B70000001" with status "ACTIVE"
    And There is a vehicle with plate "7070BBB" for company "B70000001" with status "PAUSED"

  # startBooking

  Scenario: A driver starts a booking with extras at a frozen price
    Given I act as the user "driver@sample.app"
    When I start a booking of vehicle "7070AAA" for driver "driver@sample.app" starting in 10 days for 2 days with extras:
      | name       | priceCents | quantity |
      | GPS        | 500        | 1        |
      | Child seat | 300        | 2        |
    Then The booking operation succeeds
    And The started booking has status "PENDING_PAYMENT" and a hold of about 15 minutes
    And The started booking has daily price 8000, extras 1100, taxes 3591 and total 20691 with deposit 20000
    And The started booking has 2 extras

  Scenario: A driver cannot start a booking for another driver
    Given I act as the user "driver@sample.app"
    When I start a booking of vehicle "7070AAA" for driver "other@sample.app" starting in 10 days for 2 days
    Then The booking operation is denied

  Scenario: A booking cannot be started without authentication
    When I start a booking of vehicle "7070AAA" for driver "driver@sample.app" starting in 10 days for 2 days
    Then The booking operation requires authentication

  Scenario: A booking cannot be started for a vehicle that is not active
    Given I act as the user "driver@sample.app"
    When I start a booking of vehicle "7070BBB" for driver "driver@sample.app" starting in 10 days for 2 days
    Then The booking operation fails with "Only ACTIVE vehicles can be booked"

  Scenario: A booking cannot be started with an invalid period
    Given I act as the user "driver@sample.app"
    When I start a booking of vehicle "7070AAA" for driver "driver@sample.app" starting in 10 days for 0 days
    Then The booking operation fails with "Return time must be after pickup time"

  Scenario: A booking cannot overlap another booking of the same vehicle
    Given There is a booking of vehicle "7070AAA" by driver "other@sample.app"
    And I act as the user "driver@sample.app"
    When I start a booking of vehicle "7070AAA" for driver "driver@sample.app" starting in 2 days for 2 days
    Then The booking operation fails with "The vehicle is not available for the requested period"

  Scenario: A booking cannot have an extra with a negative price
    Given I act as the user "driver@sample.app"
    When I start a booking of vehicle "7070AAA" for driver "driver@sample.app" starting in 10 days for 2 days with extras:
      | name | priceCents | quantity |
      | GPS  | -1         | 1        |
    Then The booking operation fails with "Extras must have a name, a non-negative price and a positive quantity"

  # confirmBooking

  Scenario: A driver confirms their pending booking with a payment method
    Given There is a booking of vehicle "7070AAA" by driver "driver@sample.app"
    And I act as the user "driver@sample.app"
    When I confirm the booking of driver "driver@sample.app" with payment method "pm_card_visa"
    Then The booking operation succeeds
    And The booking of driver "driver@sample.app" is "CONFIRMED" with payment reference "pm_card_visa"

  Scenario: A booking cannot be confirmed without a payment method
    Given There is a booking of vehicle "7070AAA" by driver "driver@sample.app"
    And I act as the user "driver@sample.app"
    When I confirm the booking of driver "driver@sample.app" with payment method ""
    Then The booking operation fails with "A payment method is required"

  Scenario: A booking cannot be confirmed after its hold has expired
    Given There is a booking of vehicle "7070AAA" by driver "driver@sample.app"
    And The hold of the booking of driver "driver@sample.app" expired 1 minutes ago
    And I act as the user "driver@sample.app"
    When I confirm the booking of driver "driver@sample.app" with payment method "pm_card_visa"
    Then The booking operation fails with "The payment hold of this booking has expired"

  Scenario: A booking that is not pending payment cannot be confirmed
    Given There is a booking of vehicle "7070AAA" by driver "driver@sample.app"
    And The booking of driver "driver@sample.app" has status "CANCELLED"
    And I act as the user "driver@sample.app"
    When I confirm the booking of driver "driver@sample.app" with payment method "pm_card_visa"
    Then The booking operation fails with "Only PENDING_PAYMENT bookings can be confirmed"

  Scenario: A driver cannot confirm another driver's booking
    Given There is a booking of vehicle "7070AAA" by driver "other@sample.app"
    And I act as the user "driver@sample.app"
    When I confirm the booking of driver "other@sample.app" with payment method "pm_card_visa"
    Then The booking operation fails with "Booking not found"

  # cancelBooking

  Scenario Outline: A driver cancels their own booking
    Given There is a booking of vehicle "7070AAA" by driver "driver@sample.app"
    And The booking of driver "driver@sample.app" has status "<status>"
    And I act as the user "driver@sample.app"
    When I cancel the booking of driver "driver@sample.app"
    Then The booking operation succeeds
    And The booking of driver "driver@sample.app" has stored status "CANCELLED"

    Examples:
      | status          |
      | PENDING_PAYMENT |
      | CONFIRMED       |

  Scenario: An active booking cannot be cancelled
    Given There is a booking of vehicle "7070AAA" by driver "driver@sample.app"
    And The booking of driver "driver@sample.app" has status "ACTIVE"
    And I act as the user "driver@sample.app"
    When I cancel the booking of driver "driver@sample.app"
    Then The booking operation fails with "Invalid status transition: ACTIVE -> CANCELLED"

  Scenario: An admin cancels another driver's booking
    Given There is a booking of vehicle "7070AAA" by driver "other@sample.app"
    And I am authenticated as an ADMIN
    When I cancel the booking of driver "other@sample.app"
    Then The booking operation succeeds
    And The booking of driver "other@sample.app" has stored status "CANCELLED"

  Scenario: A driver cannot cancel another driver's booking
    Given There is a booking of vehicle "7070AAA" by driver "other@sample.app"
    And I act as the user "driver@sample.app"
    When I cancel the booking of driver "other@sample.app"
    Then The booking operation fails with "Booking not found"
    And The booking of driver "other@sample.app" has stored status "PENDING_PAYMENT"

  # expirePendingBookings + scheduled job

  Scenario: The expiry job expires only unpaid bookings whose hold has passed
    Given There is a booking of vehicle "7070AAA" by driver "driver@sample.app"
    And The hold of the booking of driver "driver@sample.app" expired 1 minutes ago
    And There is a booking of vehicle "7070BBB" by driver "other@sample.app"
    And The hold of the booking of driver "other@sample.app" expires in 10 minutes
    When The booking expiry job runs
    Then The booking of driver "driver@sample.app" has stored status "EXPIRED"
    And The booking of driver "other@sample.app" has stored status "PENDING_PAYMENT"

  Scenario: An expired booking frees the vehicle for the same period
    Given There is a booking of vehicle "7070AAA" by driver "other@sample.app"
    And The hold of the booking of driver "other@sample.app" expired 1 minutes ago
    And The booking expiry job runs
    And I act as the user "driver@sample.app"
    When I start a booking of vehicle "7070AAA" for driver "driver@sample.app" starting in 2 days for 2 days
    Then The booking operation succeeds

  Scenario: The expiry job does not touch confirmed bookings
    Given There is a booking of vehicle "7070AAA" by driver "driver@sample.app"
    And The booking of driver "driver@sample.app" has status "CONFIRMED"
    And The hold of the booking of driver "driver@sample.app" expired 1 minutes ago
    When The booking expiry job runs
    Then The booking of driver "driver@sample.app" has stored status "CONFIRMED"
