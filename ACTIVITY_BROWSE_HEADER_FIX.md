# Activity browse/header routing fix

The 15.33.34 Activity pivot uses the `FEnotifications_inbox` destination, while the proxy also accepts `FEactivity` as an alias. Previously, the notifications response always returned `FEnotifications_inbox` and the Notifications title, even when the client had requested `FEactivity`. That response-ID mismatch can leave older clients holding the previous browse-tab/header state.

Changes:
- Preserve the exact `FEactivity` browse ID in the response when that alias was requested.
- Use the Activity page title for the `FEactivity` route.
- Keep `FEnotifications_inbox` and its Notifications title for the inbox route used by the 15.33.34 pivot.
- Apply the same route identity/title handling when signed out.
- Include the resolved page ID in the notifications cache key to prevent an Activity response being reused for the inbox route or vice versa.

The Vanced client APK is not modified. Minimum SDK remains API 9.
