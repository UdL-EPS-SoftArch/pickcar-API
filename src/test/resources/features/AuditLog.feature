Feature: Audit Log
    In order to keep track of sensitive operations
    As an admin
    I want admin actions, status changes and security events to be audited automatically

    Background:
        Given There is a registered admin with email "admin@sample.app" and password "password"
        And There is a registered user with email "user@sample.app" and password "password"

    Scenario: An admin status change through the API is audited
        Given I login as "admin@sample.app" with password "password"
        And There is a company with CIF "B12345678" owned by "user@sample.app" with status "APPROVED"
        And There is a vehicle with plate "1234ABC" for company "B12345678"
        When I change the status of the vehicle with plate "1234ABC" to "ACTIVE"
        Then The response code is 200
        And There is an audit entry "STATUS_CHANGE" for the vehicle with plate "1234ABC" by "admin@sample.app"

    Scenario: An admin update without status change is audited
        Given I login as "admin@sample.app" with password "password"
        And There is a company with CIF "B12345678" owned by "user@sample.app"
        When I try to change the status of the company with CIF "B12345678" to "APPROVED"
        Then The response code is 200
        And There is an audit entry "UPDATE" for the company with CIF "B12345678" by "admin@sample.app"

    Scenario: A non-admin update is not audited
        Given I login as "user@sample.app" with password "password"
        And There is a driver profile for user "user@sample.app"
        When I edit the licence front document of the driver profile for user "user@sample.app"
        Then The response code is 200
        And There is no audit entry for the driver profile of user "user@sample.app"

    Scenario: Approving a driver profile through the service is audited
        Given I am authenticated as an ADMIN
        And a DriverProfile exists with status PENDING
        When I approve the DriverProfile
        Then There is an audit entry "APPROVE" for entity type "DriverProfile" by "admin@sample.app"

    Scenario: A denied approval is audited as a security event
        Given I am authenticated as a DRIVER
        And a DriverProfile exists with status PENDING
        When I try to approve the DriverProfile
        Then the approval is denied
        And There is an audit entry "ACCESS_DENIED" for entity type "DriverProfile"

    Scenario: Only admins can list the audit log
        Given I login as "user@sample.app" with password "password"
        When I list the audit log
        Then The response code is 403

    Scenario: An admin can list the audit log
        Given I login as "admin@sample.app" with password "password"
        When I list the audit log
        Then The response code is 200

    Scenario: Audit entries cannot be created through the API
        Given I login as "admin@sample.app" with password "password"
        When I create an audit entry through the API
        Then The response code is 405

    Scenario: Audit entries cannot be deleted through the API
        Given I login as "admin@sample.app" with password "password"
        And There is an audit entry "UPDATE" for entity type "Company" and id 1
        When I delete that audit entry through the API
        Then The response code is 405
