Feature: Manage Payment
  In order to keep my payments private
  As a driver
  I want to see only the payments of my own bookings

  Background:
    Given There is a registered user with email "owner@sample.app" and password "password"
    And There is a registered user with email "driver@sample.app" and password "password"
    And There is a registered user with email "other@sample.app" and password "password"
    And There is a registered admin with email "admin@sample.app" and password "password"
    And There is a company with CIF "B30000002" owned by "owner@sample.app" with status "APPROVED"
    And There is a vehicle with plate "6666FFF" for company "B30000002" with status "ACTIVE"
    And There is a booking of vehicle "6666FFF" by driver "driver@sample.app"
    And There is a booking of vehicle "6666FFF" by driver "other@sample.app"
    And The booking of driver "driver@sample.app" has a "CHARGE" payment of 12000 with transaction "pi_driver_charge"
    And The booking of driver "other@sample.app" has a "DEPOSIT_HOLD" payment of 30000 with transaction "pi_other_hold"

  Scenario: A driver can retrieve a payment of their own booking
    Given I login as "driver@sample.app" with password "password"
    When I retrieve the payment with transaction "pi_driver_charge"
    Then The response code is 200
    And The payment has type "CHARGE", status "PENDING" and amount 12000

  Scenario: A driver cannot retrieve a payment of another driver's booking
    Given I login as "driver@sample.app" with password "password"
    When I retrieve the payment with transaction "pi_other_hold"
    Then The response code is 404

  Scenario: A driver only lists the payments of their own bookings
    Given I login as "driver@sample.app" with password "password"
    When I list the payments
    Then The response code is 200
    And The payment list has 1 payments

  Scenario: An admin lists every payment
    Given I login as "admin@sample.app" with password "password"
    When I list the payments
    Then The response code is 200
    And The payment list has 2 payments

  Scenario: A driver finds the payments of their booking but not of others
    Given I login as "driver@sample.app" with password "password"
    When I retrieve the payments of the booking of driver "driver@sample.app"
    Then The response code is 200
    And The payment list has 1 payments
    When I retrieve the payments of the booking of driver "other@sample.app"
    Then The response code is 200
    And The payment list has 0 payments

  Scenario: An anonymous user cannot list payments
    Given I'm not logged in
    When I list the payments
    Then The response code is 401

  Scenario: Payments cannot be created or deleted directly through the API
    Given I login as "driver@sample.app" with password "password"
    When I try to create a payment for the booking of driver "driver@sample.app"
    Then The response code is 405
    When I try to delete the payment with transaction "pi_driver_charge"
    Then The response code is 405
