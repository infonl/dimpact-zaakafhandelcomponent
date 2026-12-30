# Local WildFly development

If you wish run ZAC locally for development purposes, e.g. from within the IntelliJ IDEA IDE,
you can use this script to install a local WildFly instance.
These steps are part of the overall [ZAC installation instructions](../../docs/development/INSTALL.md).

Note that this local WildFly installation is _not_ used in the ZAC build process at all.

To install WildFly:

1. Run the `install-wildfly.sh` script.
2. This should install a local and configured version of WildFly in the root of this project.

The script also adds the WildFly module with the ZAC logging filter, which masks personal data in the logging
(see [Logging in ZAC](../../docs/development/logging.md#masking-personal-data-in-the-wildfly-logging)).
Run the script again after a change to that filter.

WildFly only gets the settings of [configure-wildfly.cli](../../src/main/resources/wildfly/configure-wildfly.cli),
such as the security headers, when you run this script. Run the script again after a change to that file, also when
you switch to a branch that changes it. WildFly prints a warning at its start when the file differs from the one it
was installed with. The script deletes the folder `wildfly-<version>` before it installs WildFly again.

A `CONTENT_SECURITY_POLICY` environment variable replaces the default Content-Security-Policy, so do not set it
when you want the same policy as the TEST environment.

