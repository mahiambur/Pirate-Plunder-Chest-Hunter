# Mahima Iyer
**Twist**: There is a compass powerup around the map that allows the player to get a 3 second compass that tells the general direction of the hidden treasure, the map is randomly generated while in gameplay so obstacles will randomly show up, and there is a live map on the bottom right that shows where in the map the player currently is.

**Why** : The compass uses active location techniques to calculate the angle between the player and the treasure chest and corresponds that to different hand drawn animations to display an accurate Compass that redraws in real time with the movement of the player. Furthermore, the random generation map uses randomization techniques to spawn in both active and dormant obstacles which requires some level of complexity.

## Decomposition Table
| Number | Build Step   | Oracle         |
|:-- | :------------ | :------------- |
| #1 | main frame + start page | eyes |
| #2 | top view ship movement | tests + eyes |
| #3 | ships + obstacle animations| run |
| #4 | health loss with obstacles | tests + run |
| #5 | chest ending function | run |
| #7 | enemy ship animation + player chasing | tests + eyes |
| #8 | implement game timer | eyes |
| #6 | 3 levels with speed enhancement | tests |
| #7 | moving seaweed + walls | tests + eyes|
| #8 | Twist p1: compass points to treasure location | tests |
| #9 | Twist p2: random map generation | tests + run |

## Grader Tour

| Requirement | Where to see it |
|:-------------|:--------------|
| 2+ enemies | Randomly appearing moving seaweed + enemy ships that chase you |
| 3+ things | Randomly appearing rocks that harm the player on touch, randomly generated treasure chest that ends the current level, randomly generated walls that block passing and shots|
| Twist | Compass powerup + fully functioning compass on bottom left of screen after collecting powerup, randomly generated map components |
| 3+ Stages | 1. Stage with all obstacles and slow chasing enemies 2. enemies get significantly faster at shooting and sailing 3. enemies stay fast and you only get ten cannon shots for defense. Press the button on top right to skip through |
| Animation | The rocks, seaweed, enemies are animated while shooting, chest, and pirate ship flag waves constantly, direction changes, and the shoot animation is triggered with the space bar. The seaweed and rocks are only animated when not dormant |

## Entries

### Entry 1 - Main entry page and game panel creation
**Prompt**: scrap the code that is the main game right now, create a new game similar structure to that example, and use the sprites in the folders in the code. use the entry screen BG as the first screen that a user sees. place buttons on the two buttons in the image, start and instructions. Clicking that button takes the user to the main game screen which is yet to be made
**Result**: REJECTED first diff; different sprites were falling from the top of the screen down onto the ship despite me not prompting for any gameplay features. reprompted and ACCEPTED. The dif created a base layer that had buttons on top of an image I created for the entry screen using precise coordinates and connections to empty game panels.
**Verified**: I ran Main.java and looked at the window to make sure the buttons were aligned and the panels were in the right place
**Went wrong**: The AI decided to create a faulty version of the game that had things falling out of the sky even though I did not ask for it specifically.

### Entry 2 - Top view gameplay and shooting bug addressed
**Prompts**: I asked for the movement of the player's ship to be based on WASD, for the animation to be vertically flipped with arrow keys, the shooting be implemented, and to make the map 4x the size of the viewable area.
**Result**: ACCEPTED. The diff added a lot more functionality in the game. There were no abstacles yet, but the ship was in an empty map from a top view and the cannon balls were shooting when the spacebar was pressed
**Verified**: I ran Main.java to see the GUI and the gameplay. The ship showed up where it needed to on the map and the map was larger than the viewable area so movement was not restricted.
**What went wrong** : The cannon balls weren't travelling accross the screen, they would shoot and disappear very shortly after. I continued to prompt the AI in the following tasks.

### Entry 3 - Pirate Boat Movement, Treasure, and Projectile
Prompt : I asked for the boat movement to be updated, create a more scattered water background with Graphics, use only one treasure chest as an end goal instead of a points system with many chests, fix the axis bug with palyer ship, and add obstacles.
Result : ACCEPTED. The cannons were redirected to exit out of the correct side of the ship. The cannonballs were also given projectile properties so that they could fly accross the screen and hit opponents/obstacles. The number of treasure chests was reduced to 1, and it was hidden around the map at random, and the player's ship was able to flip vertically with S and D instead of arrow keys.
Verified by: ran Main.java and watched the window
Went Wrong: nothing

### Entry 4 - Treasure Chest and Completion Timer
**Prompt**: the levels should be reached by claiming the treasure chest. Every time i claim the treasure chest, it resets the map and my position to the starter position with added difficulty. 
2nd level - enemies can sail faster and shoot faster
3rd level - you only have 10 shots before you run out of ammo.
Also, add a running timer that tells you the amount of time it took you to finish the game at the end
**Result**: ACCEPTED. The chest originally just was an addition to the palyer's score but now it marked the end of the game or level. The timer and the 2nd and 3rd levels were also implemented where the timer never stops until the third level is successfully completed or the player loses all lives.
**Verified** I verified this functionality by running the program and testing out the functions. There were no apparent bugs that needed immediate attention.
**What went wrong**: nothing, it seemed to be working as expected

### Entry 5 - Make the enemies faster and the walls unpassable
**Prompt**: I requested for the enemies in levels 2 and 3 to be sped up comparatively to enemies in level 1 and to make the walls solid so no projectiles can pass through the walls. 
**Result**: ACCEPTED. The walls were made solid and the player could not pass through the walls nor could any projectile be thrown over a wall. The enemies were also sped up in both shooting and moving speed to make the levels noticabely difficult.
**Verified**: I went ahead an ran Main.java to test the game. In the new levels with walls, the enemies kept getting stuck behind the walls, so i updated the task to include enemy wall collision avoidance.
**What went wrong**: The collisions with the walls was stopping enemies from passing through and getting to the player so I included the instruction to avoid walls.

### Entry 6 Faster Projectiles and Skip Button
**Prompt**: Make the ships and shooting on the enemy ships in levels 2 and 3 faster and add a button on the top right of the screen that allows you to skip through the levels named "demo skip"
**Results**: ACCEPTED. The ships were faster and their projectiles were also sped up. The action did not affect the quality of gameplay or animation so overall it was a successful edit.
**Verified**: I ran Main.java and played the game a couple times, testing the limits of the new enemy ships. The skip button also worked well by skipping through the levels seamlessly.
**What went wrong**: nothing, the skip button didn't mess with the life counter or the timer on the game.



