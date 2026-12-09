Feature: Booking lifecycle
  In order to reserve a vehicle at a fixed price
  As a driver
  I want my bookings to start pending payment with a frozen price and follow valid status transitions

  Background:
    Given There is a registered user with email "owner@sample.app" and password "password"
    And There is a registered user with email "driver@sample.app" and password "password"
    And There is a registered user with email "other@sample.app" and password "password"
    And There is a registered admin with email "admin@sample.app" and password "password"
    And There is a driver profile for user "driver@sample.app" with status "APPROVED"
    And There is a company with CIF "B30000001" owned by "owner@sample.app" with status "APPROVED"
    And There is a vehicle with plate "5555EEE" for company "B30000001" with status "ACTIVE"
    And There is a vehicle with plate "6666FFF" for company "B30000001" with status "PAUSED"
    And There is a booking of vehicle "5555EEE" by driver "other@sample.app"

  Scenario: An admin creates a booking that starts pending payment with a price snapshot
    Given I login as "admin@sample.app" with password "password"
    When I create a booking of vehicle "5555EEE" for driver "driver@sample.app" starting in 10 days for 2 days with status "CONFIRMED"
    Then The response code is 201
    And The booking has status "PENDING_PAYMENT"
    And The created booking belongs to driver "driver@sample.app"
    And The booking price snapshot has daily price 8000, extras 0 and taxes 3360
    And The booking total is 19360 with deposit 20000 and tax rate 0.21
    And The booking hold expires in about 15 minutes

  Scenario: A driver cannot create bookings directly through the API yet
    Given I login as "driver@sample.app" with password "password"
    When I create a booking of vehicle "5555EEE" for driver "driver@sample.app" starting in 10 days for 2 days
    Then The response code is 403
    And The error message is "Only an ADMIN can create bookings through the API"

  Scenario: A booking cannot be created when not logged in
    Given I'm not logged in
    When I create a booking of vehicle "5555EEE" for driver "driver@sample.app" starting in 10 days for 2 days
    Then The response code is 401

  Scenario: A booking must have a driver
    Given I login as "admin@sample.app" with password "password"
    When I create a booking of vehicle "5555EEE" without driver starting in 10 days for 2 days
    Then The response code is 400
    And The error message is "Booking must have an associated driver"

  Scenario: A booking must return after its pickup
    Given I login as "admin@sample.app" with password "password"
    When I create a booking of vehicle "5555EEE" for driver "driver@sample.app" starting in 10 days for 0 days
    Then The response code is 400
    And The error message is "The return time must be after the pickup time"

  Scenario: A booking cannot be created for a vehicle that is not active
    Given I login as "admin@sample.app" with password "password"
    When I create a booking of vehicle "6666FFF" for driver "driver@sample.app" starting in 10 days for 2 days
    Then The response code is 400
    And The error message is "Only ACTIVE vehicles can be booked"

  Scenario: A booking cannot overlap another booking of the same vehicle
    Given I login as "admin@sample.app" with password "password"
    When I create a booking of vehicle "5555EEE" for driver "driver@sample.app" starting in 2 days for 2 days
    Then The response code is 409
    And The error message is "The vehicle is not available for the requested period"

  Scenario: A driver cancels their own pending booking
    Given There is a booking of vehicle "5555EEE" by driver "driver@sample.app"
    And I login as "driver@sample.app" with password "password"
    When I change the status of the booking of driver "driver@sample.app" to "CANCELLED"
    Then The response code is 200
    And The booking has status "CANCELLED"

  Scenario: A driver cannot confirm their own booking
    Given There is a booking of vehicle "5555EEE" by driver "driver@sample.app"
    And I login as "driver@sample.app" with password "password"
    When I change the status of the booking of driver "driver@sample.app" to "CONFIRMED"
    Then The response code is 403
    And The error message is "Only an ADMIN can change the status of a booking to CONFIRMED"

  Scenario: A driver cannot change another driver's booking
    Given I login as "driver@sample.app" with password "password"
    When I change the status of the booking of driver "other@sample.app" to "CANCELLED"
    Then The response code is 404

  Scenario: The dates of a booking cannot be changed
    Given I login as "admin@sample.app" with password "password"
    When I move the booking of driver "other@sample.app" 5 days later
    Then The response code is 400
    And The error message is "The driver, vehicle and dates of a booking cannot be changed"

  Scenario Outline: An admin applies valid status transitions
    Given The booking of driver "other@sample.app" has status "<from>"
    And I login as "admin@sample.app" with password "password"
    When I change the status of the booking of driver "other@sample.app" to "<to>"
    Then The response code is 200
    And The booking has status "<to>"

    Examples:
      | from            | to        |
      | PENDING_PAYMENT | CONFIRMED |
      | PENDING_PAYMENT | EXPIRED   |
      | CONFIRMED       | CANCELLED |
      | CONFIRMED       | ACTIVE    |
      | ACTIVE          | COMPLETED |

  Scenario Outline: Invalid status transitions are rejected
    Given The booking of driver "other@sample.app" has status "<from>"
    And I login as "admin@sample.app" with password "password"
    When I change the status of the booking of driver "other@sample.app" to "<to>"
    Then The response code is 400
    And The error message is "Invalid status transition: <from> -> <to>"

    Examples:
      | from            | to              |
      | PENDING_PAYMENT | ACTIVE          |
      | ACTIVE          | CANCELLED       |
      | CANCELLED       | PENDING_PAYMENT |
      | COMPLETED       | ACTIVE          |
