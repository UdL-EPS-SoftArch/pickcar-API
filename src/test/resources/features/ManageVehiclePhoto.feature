Feature: Manage Vehicle Photo
    In order to show drivers what my vehicles look like
    As a company owner
    I want to manage the photos of my vehicles, hidden from other companies

    Background:
        Given There is a registered user with email "owner@sample.app" and password "password"
        And There is a registered user with email "another@sample.app" and password "password"
        And There is a company with CIF "B12345678" owned by "owner@sample.app" with status "APPROVED"
        And There is a company with CIF "B87654321" owned by "another@sample.app" with status "APPROVED"
        And There is a vehicle with plate "1234ABC" for company "B12345678"
        And There is a vehicle with plate "5678DEF" for company "B87654321"
        And There is a vehicle photo stored at "vehicles/1234ABC/front.jpg" for vehicle "1234ABC"

    Scenario: A company owner adds a photo to their vehicle
        Given I login as "owner@sample.app" with password "password"
        When I create a vehicle photo stored at "vehicles/1234ABC/rear.jpg" for vehicle "1234ABC" with sort order 1
        Then The response code is 201
        And The vehicle photo stored at "vehicles/1234ABC/rear.jpg" belongs to vehicle "1234ABC"

    Scenario: A vehicle photo needs a storage path
        Given I login as "owner@sample.app" with password "password"
        When I create a vehicle photo stored at "" for vehicle "1234ABC" with sort order 1
        Then The response code is 400
        And The error message is "must not be blank"

    Scenario: A vehicle photo cannot have a negative sort order
        Given I login as "owner@sample.app" with password "password"
        When I create a vehicle photo stored at "vehicles/1234ABC/rear.jpg" for vehicle "1234ABC" with sort order -1
        Then The response code is 400

    Scenario: A photo cannot be added to a vehicle of another company
        Given I login as "another@sample.app" with password "password"
        When I create a vehicle photo stored at "vehicles/1234ABC/intruder.jpg" for vehicle "1234ABC" with sort order 1
        Then The response code is 400
        And The vehicle photo stored at "vehicles/1234ABC/intruder.jpg" does not exist

    Scenario: A vehicle photo cannot be created without logging in
        Given I'm not logged in
        When I create a vehicle photo stored at "vehicles/1234ABC/rear.jpg" for vehicle "1234ABC" with sort order 1
        Then The response code is 401

    Scenario: A company owner can retrieve the photo of their vehicle
        Given I login as "owner@sample.app" with password "password"
        When I retrieve the vehicle photo stored at "vehicles/1234ABC/front.jpg"
        Then The response code is 200

    Scenario: An owner cannot see the photo of a vehicle of another company
        Given I login as "another@sample.app" with password "password"
        When I retrieve the vehicle photo stored at "vehicles/1234ABC/front.jpg"
        Then The response code is 404

    Scenario: An admin can see any vehicle photo
        Given I login as "admin@sample.app" with password "password"
        When I retrieve the vehicle photo stored at "vehicles/1234ABC/front.jpg"
        Then The response code is 200

    Scenario: A company owner can reorder the photos of their vehicle
        Given I login as "owner@sample.app" with password "password"
        When I change the sort order of the vehicle photo stored at "vehicles/1234ABC/front.jpg" to 3
        Then The response code is 200
        And The vehicle photo stored at "vehicles/1234ABC/front.jpg" has sort order 3

    Scenario: Another owner cannot modify a vehicle photo
        Given I login as "another@sample.app" with password "password"
        When I change the sort order of the vehicle photo stored at "vehicles/1234ABC/front.jpg" to 3
        Then The response code is 404
        And The vehicle photo stored at "vehicles/1234ABC/front.jpg" has sort order 0

    Scenario: The vehicle of a photo cannot be changed
        Given I login as "admin@sample.app" with password "password"
        When I move the vehicle photo stored at "vehicles/1234ABC/front.jpg" to vehicle "5678DEF"
        Then The response code is 403
        And The vehicle photo stored at "vehicles/1234ABC/front.jpg" belongs to vehicle "1234ABC"

    Scenario: A company owner can delete the photo of their vehicle
        Given I login as "owner@sample.app" with password "password"
        When I delete the vehicle photo stored at "vehicles/1234ABC/front.jpg"
        Then The response code is 204
        And The vehicle photo stored at "vehicles/1234ABC/front.jpg" does not exist
