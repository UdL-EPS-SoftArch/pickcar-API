Feature: Manage Booking
  In order to keep my reservations private
  As a driver
  I want to see only my own bookings and their extras

  Background:
    Given There is a registered user with email "owner@sample.app" and password "password"
    And There is a registered user with email "driver@sample.app" and password "password"
    And There is a registered user with email "other@sample.app" and password "password"
    And There is a registered admin with email "admin@sample.app" and password "password"
    And There is a company with CIF "B30000001" owned by "owner@sample.app" with status "APPROVED"
    And There is a vehicle with plate "5555EEE" for company "B30000001" with status "ACTIVE"
    And There is a booking of vehicle "5555EEE" by driver "driver@sample.app"
    And There is a booking of vehicle "5555EEE" by driver "other@sample.app"
    And The booking of driver "driver@sample.app" has an extra "Child seat" priced 1500

  Scenario: A driver can retrieve their own booking
    Given I login as "driver@sample.app" with password "password"
    When I retrieve the booking of driver "driver@sample.app"
    Then The response code is 200
    And The booking has status "PENDING_PAYMENT"

  Scenario: A driver cannot retrieve another driver's booking
    Given I login as "driver@sample.app" with password "password"
    When I retrieve the booking of driver "other@sample.app"
    Then The response code is 404

  Scenario: A driver only lists their own bookings
    Given I login as "driver@sample.app" with password "password"
    When I list the bookings
    Then The response code is 200
    And The booking list has 1 bookings

  Scenario: An admin lists every booking
    Given I login as "admin@sample.app" with password "password"
    When I list the bookings
    Then The response code is 200
    And The booking list has 2 bookings

  Scenario: A driver sees the extras of their own booking
    Given I login as "driver@sample.app" with password "password"
    When I retrieve the extras of the booking of driver "driver@sample.app"
    Then The response code is 200
    And The extras list contains "Child seat" priced 1500

  Scenario: A driver does not see the extras of another driver's booking
    Given I login as "other@sample.app" with password "password"
    When I retrieve the extras of the booking of driver "driver@sample.app"
    Then The response code is 200
    And The extras list is empty

  Scenario: Bookings cannot be created or deleted directly through the API yet
    Given I login as "driver@sample.app" with password "password"
    When I try to create a booking of vehicle "5555EEE"
    Then The response code is 405
    When I try to delete the booking of driver "driver@sample.app"
    Then The response code is 405
