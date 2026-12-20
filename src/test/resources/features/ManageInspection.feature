Feature: Manage Inspection
  In order to keep the condition of the vehicles I rent on record, privately
  As a driver
  I want to see only the inspections of my own bookings and their photos

  Background:
    Given There is a registered user with email "owner@sample.app" and password "password"
    And There is a registered user with email "driver@sample.app" and password "password"
    And There is a registered user with email "other@sample.app" and password "password"
    And There is a registered admin with email "admin@sample.app" and password "password"
    And There is a company with CIF "B30000003" owned by "owner@sample.app" with status "APPROVED"
    And There is a vehicle with plate "7777GGG" for company "B30000003" with status "ACTIVE"
    And There is a booking of vehicle "7777GGG" by driver "driver@sample.app"
    And There is a booking of vehicle "7777GGG" by driver "other@sample.app"
    And The booking of driver "driver@sample.app" has a "CHECK_IN" inspection with mileage 15000 and fuel level "FULL"
    And The booking of driver "other@sample.app" has a "CHECK_IN" inspection with mileage 20000 and fuel level "HALF"
    And The "CHECK_IN" inspection of driver "driver@sample.app" has a "REQUIRED" photo of position "FRONT"

  Scenario: A driver can retrieve an inspection of their own booking
    Given I login as "driver@sample.app" with password "password"
    When I retrieve the "CHECK_IN" inspection of driver "driver@sample.app"
    Then The response code is 200
    And The inspection has type "CHECK_IN", mileage 15000 and fuel level "FULL"

  Scenario: A driver cannot retrieve an inspection of another driver's booking
    Given I login as "driver@sample.app" with password "password"
    When I retrieve the "CHECK_IN" inspection of driver "other@sample.app"
    Then The response code is 404

  Scenario: A driver only lists the inspections of their own bookings
    Given I login as "driver@sample.app" with password "password"
    When I list the inspections
    Then The response code is 200
    And The inspection list has 1 inspections

  Scenario: An admin lists every inspection
    Given I login as "admin@sample.app" with password "password"
    When I list the inspections
    Then The response code is 200
    And The inspection list has 2 inspections

  Scenario: A driver finds the photos of their own inspection
    Given I login as "driver@sample.app" with password "password"
    When I retrieve the photos of the "CHECK_IN" inspection of driver "driver@sample.app"
    Then The response code is 200
    And The inspection photo list has 1 photos

  Scenario: An anonymous user cannot list inspections
    Given I'm not logged in
    When I list the inspections
    Then The response code is 401

  Scenario: Inspections cannot be created or deleted directly through the API
    Given I login as "driver@sample.app" with password "password"
    When I try to create a "CHECK_OUT" inspection for the booking of driver "driver@sample.app"
    Then The response code is 405
    When I try to delete the "CHECK_IN" inspection of driver "driver@sample.app"
    Then The response code is 405

  Scenario: A booking cannot have two inspections of the same type
    When I store another "CHECK_IN" inspection for the booking of driver "driver@sample.app"
    Then The inspection is rejected as a duplicate
