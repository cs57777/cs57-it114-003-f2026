package Project.Common;

//cs57 12/14/26

/** holds a player's updated score */
public class PointsPayload extends Payload {
    private int points;
    public int getPoints() {
        return points;
    }

    public void setPoints(int points) {
        this.points = points;
    }

    @Override
    public String toString() {
        return super.toString() + " Points: [" + points+ "]";
    }
    
}