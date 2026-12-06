# OS4 notification count callback

This suite compiles and executes the complete `RemoveNotifNumLimitOS4` and `SystemUIB` classes. The rule preserves `CountLimitCoordinator.attach` and replaces only the reviewed OS4 `CountLimitCoordinator$$ExternalSyntheticLambda0.onViewBound$1(NotificationEntry):void` callback. This callback selects groups exceeding Xiaomi's count quota, then dismisses an eligible notification from each such group. This does not remove system-server posting quotas or every cause of notification removal.

Run from the workspace project root:

```sh
python3 tests/os4-notification-count/run.py --output acceptance/remaining-features-next/notification-tests-new
```

The 22 host cases cover OS3/OS4 × disabled/enabled routing, exact method/overload choice, skipping the original callback, preserving attach and other bind/dismiss methods, repeated dispatch, null arguments, missing and mismatched classes/methods/owner fields, and backend failures. The dependency path uses real EzHook 1.3.0 `Hooks.createHook`, `HookFactory`, and `InvocationContext`, with API102 `Chain`; a backend adapter captures the installed hooker. The BaseHook adapter delegates to the same dependency method as the actual production overload. Android registration, class resolution, and the original callback body are host adapters. The simple quota body is only a scope witness, not a JVM execution of the ROM's DEX.

Unknown future ROM shapes fail this rule instead of falling back to broader hooks. Matching the Java shape is not bytecode identity or evidence of injection/notification behavior on a phone.
