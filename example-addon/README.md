# Example Nova Client add-on

This standalone Java project demonstrates the `ClientModule` service-provider contract.

1. Build the parent Nova Client project first.
2. Build this folder with Gradle 9.9.1+ and JDK 25 (`gradle build`).
3. Copy `build/libs/nova-welcome-addon-1.0.0.jar` to `config/nova_client/modules/`.
4. Restart Minecraft and open the Nova Client menu with Right Shift.

The add-on only logs lifecycle messages. Its two sample settings demonstrate the supported setting types.
