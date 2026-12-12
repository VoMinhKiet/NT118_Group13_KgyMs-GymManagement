# Dated meal calendar

The Member meal calendar is stored locally per UID. The calendar screen, Nutrition Dashboard, and Home all read the same dated entries. Each date and meal slot holds one planned dish and the eating preferences used for that dish. The diary remains separate and can hold multiple actual meals per slot. Logging a planned dish copies the current recipe snapshot into the diary through the existing intake repository.

## Importing weekly menus

The legacy weekly menu stores weekday indexes without calendar dates. The first initialization of the dated calendar records the Monday of the current local week. An available legacy menu is copied once into that week. If the menu is only downloaded later, it still uses the recorded week. Dated edits and deletions take precedence over the import. If the legacy repository reports a conflict before import, choosing a legacy version resolves that conflict first. After import, changes on the legacy path do not rewrite the dated calendar.

The old local and Firebase weekly records are retained. The dated calendar does not write an import or scheduled meals to Firebase. The existing weekly repository still handles previous legacy changes through its original sync path.

## Scope of an edit

Preview generation is in memory. Confirmation writes selected dates and meal slots together. Overlaps require an explicit choice to keep the existing meal or replace the overlapping slot. Removing a date range removes the planned entries in that range. The diary, targets, and history of other dates are independent.

## Separate Firebase rollout

The current Rules for `memberNutritionPlans` validate the legacy shape with numbered weekday keys. Dated keys and per-slot preferences cannot be written under that contract. New calendar entries therefore stay on this device.

For cross-device support, review a versioned contract for UID-scoped dated entries and explicit deletions. Agree on server-side collision handling and how multiple devices import an existing local calendar before enabling writes. Test Rules and migration against the isolated Firebase emulator, including older clients that continue using the weekly path. Deploy the new Rules separately with explicit approval, then enable the dated sync adapter. The M4 intake and goals paths and their default sync flag are outside this rollout.
