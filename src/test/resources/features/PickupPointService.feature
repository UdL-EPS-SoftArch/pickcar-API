Feature: Pickup point service
  In order to tell drivers where to collect my vehicles
  As a company owner
  I want to add pickup points to my company and deactivate them when they have no future bookings

  Background:
    Given There is a registered user with email "owner@sample.app" and password "password"
    And There is a registered user with email "another@sample.app" and password "password"
    And There is a registered user with email "driver@sample.app" and password "password"
    And There is a company with CIF "B12345678" owned by "owner@sample.app" with status "APPROVED"
    And There is a pickup point named "Lleida Centre" for company "B12345678"
    And There is a vehicle with plate "1234ABC" for company "B12345678" with status "ACTIVE"
    And The vehicle with plate "1234ABC" is at pickup point "Lleida Centre"

  Scenario: The company owner adds an active pickup point
    Given I act as the user "owner@sample.app"
    When I add a pickup point named "Lleida Station" to company "B12345678"
    Then The pickup point operation succeeds
    And The pickup point named "Lleida Station" belongs to company "B12345678"
    And The pickup point named "Lleida Station" is active

  Scenario: An admin can add a pickup point to any company
    Given I act as the user "admin@sample.app"
    When I add a pickup point named "Lleida Station" to company "B12345678"
    Then The pickup point operation succeeds
    And The pickup point named "Lleida Station" belongs to company "B12345678"

  Scenario: Only the company owner or an admin can add pickup points
    Given I act as the user "another@sample.app"
    When I add a pickup point named "Intruder Point" to company "B12345678"
    Then The pickup point operation fails with "Only the owner or a fleet manager of the company, or an ADMIN, can manage its pickup points"
    And There is no pickup point named "Intruder Point"

  Scenario: Pickup points cannot be managed without authentication
    Given I act as an anonymous user
    When I add a pickup point named "Anonymous Point" to company "B12345678"
    Then The pickup point operation fails with "Authentication is required"
    And There is no pickup point named "Anonymous Point"

  Scenario: Pickup point data is validated
    Given I act as the user "owner@sample.app"
    When I add a pickup point named "Nowhere" to company "B12345678" at latitude 95.0
    Then The pickup point operation fails with "must be less than or equal to 90.0"
    And There is no pickup point named "Nowhere"

  Scenario: The company owner deactivates a pickup point without future bookings
    Given I act as the user "owner@sample.app"
    When I deactivate through the service the pickup point named "Lleida Centre"
    Then The pickup point operation succeeds
    And The pickup point named "Lleida Centre" is not active

  Scenario: Only the company owner or an admin can deactivate a pickup point
    Given I act as the user "another@sample.app"
    When I deactivate through the service the pickup point named "Lleida Centre"
    Then The pickup point operation fails with "Only the owner or a fleet manager of the company, or an ADMIN, can manage its pickup points"
    And The pickup point named "Lleida Centre" is active

  Scenario: An inactive pickup point cannot be deactivated again
    Given The pickup point named "Lleida Centre" has been deactivated
    And I act as the user "owner@sample.app"
    When I deactivate through the service the pickup point named "Lleida Centre"
    Then The pickup point operation fails with "The pickup point is already inactive"

  Scenario: A pickup point with future bookings cannot be deactivated
    Given There is a booking of vehicle "1234ABC" by driver "driver@sample.app"
    And I act as the user "owner@sample.app"
    When I deactivate through the service the pickup point named "Lleida Centre"
    Then The pickup point operation fails with "A pickup point with future bookings cannot be deactivated"
    And The pickup point named "Lleida Centre" is active

  Scenario Outline: Finished bookings do not prevent deactivating a pickup point
    Given There is a booking of vehicle "1234ABC" by driver "driver@sample.app"
    And The booking of driver "driver@sample.app" has status "<status>"
    And I act as the user "owner@sample.app"
    When I deactivate through the service the pickup point named "Lleida Centre"
    Then The pickup point operation succeeds
    And The pickup point named "Lleida Centre" is not active

    Examples:
      | status    |
      | CANCELLED |
      | EXPIRED   |
      | COMPLETED |

  Scenario: A booking that has already been returned does not prevent deactivating a pickup point
    Given There is a booking of vehicle "1234ABC" by driver "driver@sample.app"
    And The booking of driver "driver@sample.app" is confirmed for pickup in -5 days
    And I act as the user "owner@sample.app"
    When I deactivate through the service the pickup point named "Lleida Centre"
    Then The pickup point operation succeeds
    And The pickup point named "Lleida Centre" is not active
