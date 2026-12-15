# Project Lifeboat

A browser build of **Shattered Pixel Dungeon 4.0.3**, using the upstream source pinned by commit `0fbf411d7e785c4cd99e2459d5361e2c534d65f6`.

## Current status

- The browser build compiles successfully.
- The browser package and GitHub Pages deployment both completed successfully in workflow run `49626283774` (commit `cc5c26d6aadc346b007dad426d21882503875b2b`).
- The browser runtime still needs hands-on testing. A successful compile/deploy is not proof that all scenes, gameplay, saves, and WebGL paths work.

## Play

The deployed browser build is available at the repository's GitHub Pages site:
https://witchking7986.github.io/Project-Lifeboat/

## Development approach

The repository is a browser-target overlay, not a fork containing a second copy of all game source. The workflow checks out the exact upstream 4.0.3 source, applies browser compatibility patches, builds the web target, packages it, and deploys it.

The compatibility changes currently include TeaVM startup/output fixes, Arabic Unicode compatibility, browser platform behavior, and WebGL vertex-buffer handling. See the workflow file for the exact patch script.

## Testing still required

Test a fresh start, hero selection, title/menu text, movement, combat, inventory, item use, floor transitions, boss/quest progression, save/load, refresh persistence, and browser restart persistence. Check console/runtime errors on both desktop Chrome and mobile browsers if available.
