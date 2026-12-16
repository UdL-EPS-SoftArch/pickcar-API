Feature: Manage Vehicle Extra
    In order to offer drivers additional services with my vehicles
    As a company owner
    I want to manage the extras of my vehicles, hidden from other companies

    Background:
        Given There is a registered user with email "owner@sample.app" and password "password"
        And There is a registered user with email "another@sample.app" and password "password"
        And There is a company with CIF "B12345678" owned by "owner@sample.app" with status "APPROVED"
        And There is a company with CIF "B87654321" owned by "another@sample.app" with status "APPROVED"
        And There is a vehicle with plate "1234ABC" for company "B12345678"
        And There is a vehicle with plate "5678DEF" for company "B87654321"
        And There is a vehicle extra named "Child seat" for vehicle "1234ABC"

    Scenario: A company owner adds an extra to their vehicle
        Given I login as "owner@sample.app" with password "password"
        When I create a vehicle extra named "GPS" for vehicle "1234ABC" priced 500 cents per booking
        Then The response code is 201
        And The vehicle extra named "GPS" belongs to vehicle "1234ABC"

    Scenario: A vehicle extra needs a name
        Given I login as "owner@sample.app" with password "password"
        When I create a vehicle extra named "" for vehicle "1234ABC" priced 500 cents per booking
        Then The response code is 400
        And The error message is "must not be blank"

    Scenario: A vehicle extra cannot have a negative price
        Given I login as "owner@sample.app" with password "password"
        When I create a vehicle extra named "GPS" for vehicle "1234ABC" priced -1 cents per booking
        Then The response code is 400

    Scenario: An extra cannot be added to a vehicle of another company
        Given I login as "another@sample.app" with password "password"
        When I create a vehicle extra named "Intruder extra" for vehicle "1234ABC" priced 500 cents per booking
        Then The response code is 400
        And The vehicle extra named "Intruder extra" does not exist

    Scenario: A vehicle extra cannot be created without logging in
        Given I'm not logged in
        When I create a vehicle extra named "GPS" for vehicle "1234ABC" priced 500 cents per booking
        Then The response code is 401

    Scenario: A company owner can retrieve the extra of their vehicle
        Given I login as "owner@sample.app" with password "password"
        When I retrieve the vehicle extra named "Child seat"
        Then The response code is 200

    Scenario: An owner cannot see the extra of a vehicle of another company
        Given I login as "another@sample.app" with password "password"
        When I retrieve the vehicle extra named "Child seat"
        Then The response code is 404

    Scenario: An admin can see any vehicle extra
        Given I login as "admin@sample.app" with password "password"
        When I retrieve the vehicle extra named "Child seat"
        Then The response code is 200

    Scenario: A company owner can change the price of an extra
        Given I login as "owner@sample.app" with password "password"
        When I change the price of the vehicle extra named "Child seat" to 1200 cents per booking
        Then The response code is 200
        And The vehicle extra named "Child seat" costs 1200 cents per booking

    Scenario: Another owner cannot modify a vehicle extra
        Given I login as "another@sample.app" with password "password"
        When I change the price of the vehicle extra named "Child seat" to 1 cents per booking
        Then The response code is 404

    Scenario: The vehicle of an extra cannot be changed
        Given I login as "admin@sample.app" with password "password"
        When I move the vehicle extra named "Child seat" to vehicle "5678DEF"
        Then The response code is 403
        And The vehicle extra named "Child seat" belongs to vehicle "1234ABC"

    Scenario: A company owner can delete the extra of their vehicle
        Given I login as "owner@sample.app" with password "password"
        When I delete the vehicle extra named "Child seat"
        Then The response code is 204
        And The vehicle extra named "Child seat" does not exist
