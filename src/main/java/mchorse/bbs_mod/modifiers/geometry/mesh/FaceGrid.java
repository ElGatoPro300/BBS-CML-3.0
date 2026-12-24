package mchorse.bbs_mod.modifiers.geometry.mesh;

/**
 * The cut of a face as rows and columns of points. A triangle is a grid whose first row is a single corner, the one in front of the edge that needs the fewest
 * parts, so a long and thin one is cut across and not into crumbs. Zero-UI.
 *
 * @param corners the corner of the face at each of the four of the grid: the first row from its start to its end, then the last one from its end to its start
 * @param parts   of the edge that leaves each corner of the face
 * @param rows    cells along the edges that go down from the first row
 * @param columns cells along the rows
 */
record FaceGrid(int[] corners, int[] parts, int rows, int columns)
{
    /** @param parts of the edge that leaves each corner of the face */
    static FaceGrid of(int[] parts)
    {
        if (parts.length == 4)
        {
            return new FaceGrid(new int[] {0, 1, 2, 3}, parts, Math.max(parts[1], parts[3]), Math.max(parts[0], parts[2]));
        }

        int top = 0;

        for (int corner = 1; corner < 3; corner++)
        {
            top = parts[(corner + 1) % 3] < parts[(top + 1) % 3] ? corner : top;
        }

        int second = (top + 1) % 3;
        int third = (top + 2) % 3;

        return new FaceGrid(new int[] {top, top, second, third}, parts, Math.max(parts[top], parts[third]), parts[second]);
    }

    boolean isTriangle()
    {
        return this.corners[0] == this.corners[1];
    }

    /**
     * The point that is drawn at a spot of the grid. An edge can need fewer parts than its side of the grid has: there, the points left over are the one before
     * them, so the faces on both sides of the edge have the same ones and nothing opens between them.
     *
     * @return its row and its column
     */
    int[] pointAt(int row, int column)
    {
        if (row == 0 && this.isTriangle())
        {
            return new int[] {0, 0};
        }

        if (row == 0 || row == this.rows)
        {
            int side = row == 0 ? 0 : 2;
            int over = (side == 0 ? column : this.columns - column) % (this.columns / this.parts[this.corners[side]]);

            column += side == 0 ? -over : over;
        }
        else if (column == 0 || column == this.columns)
        {
            int side = column == 0 ? 3 : 1;
            int over = (side == 1 ? row : this.rows - row) % (this.rows / this.parts[this.corners[side]]);

            row += side == 1 ? -over : over;
        }

        return new int[] {row, row == 0 && this.isTriangle() ? 0 : column};
    }

    /** @return how much of each corner of the face a point is, in as many numbers as the face has corners */
    float[] weights(int row, int column)
    {
        float[] weights = new float[this.isTriangle() ? 3 : 4];
        float down = (float) row / this.rows;
        float along = (float) column / this.columns;

        weights[this.corners[0]] += (1F - along) * (1F - down);
        weights[this.corners[1]] += along * (1F - down);
        weights[this.corners[2]] += along * down;
        weights[this.corners[3]] += (1F - along) * down;

        return weights;
    }
}
