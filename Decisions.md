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
|:-------------:|:--------------:|
| 2+ enemies | Randomly appearing moving seaweed + enemy ships that chase you |
| 3+ things | Randomly appearing rocks, randomly generated treasure chest, randomly generated walls|
| Twist | Compass powerup + fully functioning compass on bottom left of screen after collecting powerup, randomly generated map components |
| 3+ Stages | 1. Stage with all obstacles and slow chasing enemies 2. enemies get significantly faster at shooting and sailing 3. enemies stay fast and you only get ten cannon shots for defense |
| Animation | The rocks, seaweed, enemies, and pirate ship are all animated. The seaweed and rocks are only animated when not dormant |


