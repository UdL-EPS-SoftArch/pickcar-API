Feature: Manage Pickup Point
    In order to tell drivers where to collect my vehicles
    As a company owner
    I want to manage the pickup points of my companies, hidden from other companies

    Background:
        Given There is a registered user with email "owner@sample.app" and password "password"
        And There is a registered user with email "another@sample.app" and password "password"
        And There is a company with CIF "B12345678" owned by "owner@sample.app" with status "APPROVED"
        And There is a company with CIF "B87654321" owned by "another@sample.app" with status "APPROVED"
        And There is a pickup point named "Lleida Centre" for company "B12345678"

    Scenario: A company owner creates an active pickup point for their company
        Given I login as "owner@sample.app" with password "password"
        When I create a pickup point named "Lleida Station" for company "B12345678" at latitude 41.6206 and longitude 0.6330
        Then The response code is 201
        And The pickup point named "Lleida Station" belongs to company "B12345678"
        And The pickup point named "Lleida Station" is active

    Scenario: A pickup point needs a name
        Given I login as "owner@sample.app" with password "password"
        When I create a pickup point named "" for company "B12345678" at latitude 41.6206 and longitude 0.6330
        Then The response code is 400
        And The error message is "must not be blank"

    Scenario: A pickup point needs valid coordinates
        Given I login as "owner@sample.app" with password "password"
        When I create a pickup point named "Nowhere" for company "B12345678" at latitude 95.0 and longitude 0.6330
        Then The response code is 400

    Scenario: A pickup point cannot be created for a company owned by another user
        Given I login as "another@sample.app" with password "password"
        When I create a pickup point named "Intruder Point" for company "B12345678" at latitude 41.6206 and longitude 0.6330
        Then The response code is 400

    Scenario: A pickup point cannot be created without logging in
        Given I'm not logged in
        When I create a pickup point named "Anonymous Point" for company "B12345678" at latitude 41.6206 and longitude 0.6330
        Then The response code is 401

    Scenario: A company owner can retrieve their own pickup point
        Given I login as "owner@sample.app" with password "password"
        When I retrieve the pickup point named "Lleida Centre"
        Then The response code is 200

    Scenario: An owner cannot see a pickup point of another company
        Given I login as "another@sample.app" with password "password"
        When I retrieve the pickup point named "Lleida Centre"
        Then The response code is 404

    Scenario: An admin can see any pickup point
        Given I login as "admin@sample.app" with password "password"
        When I retrieve the pickup point named "Lleida Centre"
        Then The response code is 200

    Scenario: A company owner can deactivate their pickup point
        Given I login as "owner@sample.app" with password "password"
        When I deactivate the pickup point named "Lleida Centre"
        Then The response code is 200
        And The pickup point named "Lleida Centre" is not active

    Scenario: A pickup point with future bookings cannot be deactivated
        Given There is a registered user with email "driver@sample.app" and password "password"
        And There is a vehicle with plate "1234ABC" for company "B12345678" with status "ACTIVE"
        And The vehicle with plate "1234ABC" is at pickup point "Lleida Centre"
        And There is a booking of vehicle "1234ABC" by driver "driver@sample.app"
        And I login as "owner@sample.app" with password "password"
        When I deactivate the pickup point named "Lleida Centre"
        Then The response code is 409
        And The pickup point named "Lleida Centre" is active

    Scenario: Another owner cannot modify a pickup point
        Given I login as "another@sample.app" with password "password"
        When I deactivate the pickup point named "Lleida Centre"
        Then The response code is 404
        And The pickup point named "Lleida Centre" is active

    Scenario: The company of a pickup point cannot be changed
        Given I login as "admin@sample.app" with password "password"
        When I change the company of the pickup point named "Lleida Centre" to "B87654321"
        Then The response code is 403
        And The pickup point named "Lleida Centre" belongs to company "B12345678"

    Scenario: A company owner can delete their pickup point
        Given I login as "owner@sample.app" with password "password"
        When I delete the pickup point named "Lleida Centre"
        Then The response code is 204
        And The pickup point named "Lleida Centre" no longer exists
