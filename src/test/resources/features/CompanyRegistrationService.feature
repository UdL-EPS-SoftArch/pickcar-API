Feature: Company registration service
  In order to operate as a rental company on PickCar
  As a company owner
  I want to register my company with a valid and unique CIF and have it reviewed by an administrator

  Background:
    Given There is a registered user with email "owner@sample.app" and password "password"
    And I am authenticated as a DRIVER with email "owner@sample.app"

  Scenario: Register a company with a valid CIF
    When I register a company with CIF "B25000001" for user "owner@sample.app"
    Then The company registration succeeds
    And The company with CIF "B25000001" has status "PENDING"
    And The company with CIF "B25000001" is owned by "owner@sample.app"

  Scenario: The CIF is stored trimmed and in upper case
    When I register a company with CIF " b25000002 " for user "owner@sample.app"
    Then The company registration succeeds
    And The company with CIF "B25000002" has status "PENDING"

  Scenario Outline: Reject a CIF with an invalid format
    When I register a company with CIF "<cif>" for user "owner@sample.app"
    Then The company registration fails with "Invalid CIF format"
    And There is no company with CIF "<cif>"

    Examples:
      | cif        |
      | 12345678B  |
      | B1234567   |
      | B123456789 |
      | I12345678  |
      | B1234567K  |
      |            |

  Scenario: Reject a CIF that is already registered
    Given There is a company with CIF "B25000003" owned by "owner@sample.app"
    When I register a company with CIF "b25000003" for user "owner@sample.app"
    Then The company registration fails with "CIF already registered"

  Scenario: A user cannot register a company for another user
    Given I am authenticated as a DRIVER
    When I register a company with CIF "B25000006" for user "owner@sample.app"
    Then The company registration fails with "Access Denied"
    And There is no company with CIF "B25000006"

  Scenario: An admin registers a company for another user
    Given I am authenticated as an ADMIN
    When I register a company with CIF "B25000007" for user "owner@sample.app"
    Then The company registration succeeds
    And The company with CIF "B25000007" is owned by "owner@sample.app"

  Scenario: Reject an owner that does not exist
    Given I am authenticated as an ADMIN
    When I register a company with CIF "B25000004" for a user that does not exist
    Then The company registration fails with "User not found"
    And There is no company with CIF "B25000004"

  Scenario: Reject a company without documents
    When I register a company with CIF "B25000005" without documents for user "owner@sample.app"
    Then The company registration fails with "must not be blank"
    And There is no company with CIF "B25000005"
